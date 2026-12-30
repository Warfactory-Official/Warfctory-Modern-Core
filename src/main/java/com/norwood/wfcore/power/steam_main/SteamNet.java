package com.norwood.wfcore.power.steam_main;

import com.gregtechceu.gtceu.api.pipenet.Node;
import com.gregtechceu.gtceu.api.pipenet.PipeNet;
import com.gregtechceu.gtceu.utils.GTUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import com.norwood.wfcore.reactor.SteamGrade;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * One connected steam main, solved as a whole. It stores no steam: every millibucket goes from one neighbour to
 * another within a call, so splitting, saving and unloading cannot make or lose any.
 * <p>
 * With region threading a push from a region worker reaches only neighbours its region owns; the level tick, on the
 * server thread, moves the rest.
 */
public class SteamNet extends PipeNet<SteamMainProperties> {

    private static final SteamGrade[] CARRIED = { SteamGrade.SUPERCRITICAL, SteamGrade.SUPERHEATED,
            SteamGrade.HIGH_PRESSURE };
    private static final int PRESSURE_TICKS = 20;

    private static final ThreadLocal<List<SteamNet>> ENTERED = ThreadLocal.withInitial(ArrayList::new);

    static volatile SteamRegions regions = ModList.get().isLoaded("tessellate") ? new TessellateSteamRegions() :
            SteamRegions.NONE;

    private static final class Endpoint {

        final BlockPos pos;
        final Direction face;
        @Nullable
        BlockCapabilityCache<IFluidHandler, Direction> cache;

        Endpoint(BlockPos pos, Direction face) {
            this.pos = pos;
            this.face = face;
        }
    }

    private record Endpoints(int version, int nodes, List<Endpoint> all) {}

    private final AtomicInteger version = new AtomicInteger();
    @Nullable
    private volatile Endpoints endpoints;
    private long budgetTick = Long.MIN_VALUE;
    private long used;
    private volatile long flowTick = Long.MIN_VALUE / 2;

    public SteamNet(LevelSteamNet world) {
        super(world);
    }

    public static boolean carries(FluidStack stack) {
        for (SteamGrade grade : CARRIED) {
            if (stack.getFluid() == grade.fluid()) return true;
        }
        return false;
    }

    /** Whether steam passed in the last second. */
    public boolean pressurised(ServerLevel level) {
        return level.getGameTime() - flowTick <= PRESSURE_TICKS;
    }

    /** Steam offered to the net by the neighbour at {@code from}. */
    public int push(ServerLevel level, FluidStack stack, @Nullable BlockPos from, FluidAction action) {
        if (!carries(stack)) return 0;
        List<SteamNet> entered = ENTERED.get();
        if (entered.contains(this)) return 0;
        long tick = level.getGameTime();
        int amount = action.execute() ? take(tick, stack.getAmount()) :
                (int) Math.min(stack.getAmount(), remaining(tick));
        if (amount <= 0) return 0;
        int moved = 0;
        entered.add(this);
        try {
            List<IFluidHandler> sinks = neighbours(level, from);
            long[] share = shares(sinks, stack, amount);
            for (int i = 0; i < share.length; i++) {
                if (share[i] == 0) continue;
                moved += action.simulate() ? (int) share[i] :
                        sinks.get(i).fill(stack.copyWithAmount((int) share[i]), action);
            }
        } finally {
            entered.removeLast();
            if (action.execute()) giveBack(tick, amount - moved);
        }
        if (action.execute() && moved > 0) flowTick = tick;
        return moved;
    }

    void tick(ServerLevel level) {
        if (remaining(level.getGameTime()) <= 0 || endpoints().size() < 2) return;
        List<SteamNet> entered = ENTERED.get();
        entered.add(this);
        try {
            List<IFluidHandler> handlers = neighbours(level, null);
            if (handlers.size() < 2) return;
            for (SteamGrade grade : CARRIED) {
                pull(level, handlers, grade);
            }
        } finally {
            entered.removeLast();
        }
    }

    private void pull(ServerLevel level, List<IFluidHandler> handlers, SteamGrade grade) {
        long tick = level.getGameTime();
        if (remaining(tick) <= 0) return;
        FluidStack one = grade.stack(1);
        List<IFluidHandler> sources = new ArrayList<>();
        List<IFluidHandler> sinks = new ArrayList<>();
        for (IFluidHandler handler : handlers) {
            (handler.fill(one, FluidAction.SIMULATE) > 0 ? sinks : sources).add(handler);
        }
        if (sinks.isEmpty()) return;
        for (IFluidHandler source : sources) {
            int budget = (int) remaining(tick);
            if (budget <= 0) return;
            int offered = source.drain(grade.stack(budget), FluidAction.SIMULATE).getAmount();
            if (offered <= 0) continue;
            long[] share = shares(sinks, one, offered);
            for (int i = 0; i < share.length; i++) {
                if (share[i] == 0) continue;
                int accepted = sinks.get(i).fill(grade.stack((int) share[i]), FluidAction.EXECUTE);
                if (accepted <= 0) continue;
                source.drain(grade.stack(accepted), FluidAction.EXECUTE);
                take(tick, accepted);
                flowTick = tick;
            }
        }
    }

    private static long[] shares(List<IFluidHandler> sinks, FluidStack steam, int amount) {
        long[] demand = new long[sinks.size()];
        FluidStack offer = steam.copyWithAmount(amount);
        for (int i = 0; i < demand.length; i++) {
            demand[i] = sinks.get(i).fill(offer, FluidAction.SIMULATE);
        }
        return SteamShare.split(demand, amount);
    }

    private synchronized long remaining(long tick) {
        if (tick != budgetTick) {
            budgetTick = tick;
            used = 0;
        }
        return (long) SteamMainContent.THROUGHPUT.get() - used;
    }

    private synchronized int take(long tick, int wanted) {
        int granted = (int) Math.max(0, Math.min(wanted, remaining(tick)));
        used += granted;
        return granted;
    }

    private synchronized void giveBack(long tick, int unused) {
        if (tick == budgetTick) used -= unused;
    }

    private List<IFluidHandler> neighbours(ServerLevel level, @Nullable BlockPos except) {
        SteamRegions threads = regions;
        boolean worker = threads.worker();
        List<IFluidHandler> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        for (Endpoint end : endpoints()) {
            if (!worker) threads.lease(level, end.pos);
            else if (!threads.owns(level, end.pos)) continue;
            if (end.pos.equals(except) || seen.contains(end.pos)) continue;
            IFluidHandler handler = worker ? threads.lookup(level, end.pos, end.face) : cached(level, end);
            if (handler == null) continue;
            seen.add(end.pos);
            out.add(handler);
        }
        return out;
    }

    @Nullable
    private static IFluidHandler cached(ServerLevel level, Endpoint end) {
        if (end.cache == null) {
            end.cache = BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK, level, end.pos, end.face);
        }
        return end.cache.getCapability();
    }

    private List<Endpoint> endpoints() {
        Endpoints current = endpoints;
        int now = version.get();
        int nodes = getAllNodes().size();
        if (current != null && current.version == now && current.nodes == nodes) return current.all;
        List<Endpoint> found = new ArrayList<>();
        for (Map.Entry<BlockPos, Node<SteamMainProperties>> node : getAllNodes().entrySet()) {
            for (Direction side : GTUtil.DIRECTIONS) {
                if ((node.getValue().openConnections & 1 << side.ordinal()) == 0) continue;
                BlockPos target = node.getKey().relative(side);
                if (!containsNode(target)) found.add(new Endpoint(target, side.getOpposite()));
            }
        }
        endpoints = new Endpoints(now, nodes, found);
        return found;
    }

    @Override
    public void onNeighbourUpdate(BlockPos from) {
        version.incrementAndGet();
    }

    @Override
    public void onPipeConnectionsUpdate() {
        version.incrementAndGet();
    }

    @Override
    protected void writeNodeData(SteamMainProperties data, CompoundTag tag) {}

    @Override
    protected SteamMainProperties readNodeData(CompoundTag tag) {
        return SteamMainProperties.INSTANCE;
    }
}
