package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.common.block.CableBlock;
import com.gregtechceu.gtceu.common.data.GTDamageTypes;
import com.gregtechceu.gtceu.common.data.GTMaterialBlocks;
import com.gregtechceu.gtceu.utils.GTUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.powerline.client.PowerLinesClient;
import com.wf.wflib.core.api.HitRouter;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

public class PylonBlockEntity extends BlockEntity {

    private static final int RECONCILE_PERIOD = 100;
    private static final double ZAP_REACH = 0.1;

    private volatile List<Span> spans = List.of();
    private volatile Port[] ports;
    private volatile Inlet[] inlets;
    private int heatBucket;
    boolean suppressDrops;

    public record Port(BlockPos cell, Direction face, int nodes) {}

    public PylonBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public PylonKind kind() {
        return block().kind;
    }

    private PowerlineBlock block() {
        return (PowerlineBlock) getBlockState().getBlock();
    }

    public Vec3[] mounts() {
        BlockState state = getBlockState();
        return kind().mounts(worldPosition, block().yaw(state), block().facing(state));
    }

    public List<Span> spans() {
        return spans;
    }

    @Nullable
    public Span span(int node, BlockPos other, int otherNode) {
        for (Span s : spans) if (s.is(node, other, otherNode)) return s;
        return null;
    }

    @Nullable
    public CableBlock nodeWire(int node) {
        for (Span s : spans) if (s.node == node) return s.wire;
        return null;
    }

    /** Node whose mount lies nearest the ray {@code eye + t*look}, t > 0. */
    int aimedNode(Vec3 eye, Vec3 look) {
        Vec3[] m = mounts();
        int best = 0;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < m.length; i++) {
            Vec3 rel = m[i].subtract(eye);
            double t = Math.max(0, rel.dot(look));
            double d = rel.subtract(look.scale(t)).lengthSqr();
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    Port[] ports() {
        Port[] p = ports;
        if (p == null) {
            BlockState state = getBlockState();
            List<PylonKind.PortAt> at = kind().ports(block().yaw(state), block().facing(state));
            p = new Port[at.size()];
            for (int i = 0; i < p.length; i++) {
                PylonKind.PortAt a = at.get(i);
                p[i] = new Port(worldPosition.offset(a.offset()), a.face(), a.nodes());
            }
            ports = p;
        }
        return p;
    }

    @Nullable
    IEnergyContainer inlet(BlockPos cell, @Nullable Direction face) {
        Port[] p = ports();
        Inlet[] in = inlets;
        if (in == null) {
            in = new Inlet[p.length];
            for (int i = 0; i < p.length; i++) in[i] = new Inlet(p[i]);
            inlets = in;
        }
        for (int i = 0; i < p.length; i++) {
            if (p[i].face == face && p[i].cell.equals(cell)) return in[i];
        }
        return null;
    }

    @Nullable
    static PylonBlockEntity loaded(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        return level.getBlockEntity(pos) instanceof PylonBlockEntity p ? p : null;
    }

    void addSpan(Span span) {
        List<Span> next = new ArrayList<>(spans);
        next.add(span);
        spans = List.copyOf(next);
        changed();
    }

    @Nullable
    Span removeSpan(int node, BlockPos other, int otherNode) {
        Span removed = null;
        List<Span> next = new ArrayList<>(spans.size());
        for (Span s : spans) {
            if (removed == null && s.is(node, other, otherNode)) removed = s;
            else next.add(s);
        }
        if (removed == null) return null;
        if (removed.state != null) removed.state.removed = true;
        spans = List.copyOf(next);
        changed();
        return removed;
    }

    private void replaceSpan(Span old, Span now) {
        List<Span> next = new ArrayList<>(spans);
        next.set(next.indexOf(old), now);
        spans = List.copyOf(next);
        changed();
    }

    int disconnectAll() {
        return disconnect(s -> true);
    }

    int disconnectNode(int node) {
        return disconnect(s -> s.node == node);
    }

    private int disconnect(Predicate<Span> cut) {
        List<Span> keep = new ArrayList<>(spans.size());
        int n = 0;
        for (Span s : spans) {
            if (!cut.test(s)) {
                keep.add(s);
                continue;
            }
            n++;
            PylonBlockEntity far = loaded(level, s.other);
            if (far != null) far.removeSpan(s.otherNode, worldPosition, s.node);
            if (s.state != null) s.state.removed = true;
            if (!suppressDrops) dropWire(s);
        }
        spans = List.copyOf(keep);
        changed();
        return n;
    }

    private void dropWire(Span s) {
        int count = s.length;
        while (count > 0) {
            ItemStack stack = new ItemStack(s.wire.asItem());
            int n = Math.min(count, stack.getMaxStackSize());
            stack.setCount(n);
            count -= n;
            Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5,
                    worldPosition.getZ() + 0.5, stack);
        }
    }

    private void changed() {
        sync();
        if (level instanceof ServerLevel server) PowerLineNet.invalidate(server);
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, PylonBlockEntity be) {
        if ((level.getGameTime() + pos.hashCode()) % RECONCILE_PERIOD == 0) be.reconcile();
        int bucket = 0;
        for (Span span : be.spans) {
            SpanState st = span.state;
            if (st == null) continue;
            if (st.hot()) be.updateHeat(span, st);
            if (!st.removed && !span.insulated() && span.lossPerBlock > 0) be.zap(span, st);
            bucket = Math.max(bucket, st.temperature / 100);
        }
        if (bucket != be.heatBucket) {
            be.heatBucket = bucket;
            be.sync();
        }
    }

    private void reconcile() {
        for (Span s : spans) {
            if (!level.isLoaded(s.other)) continue;
            PylonBlockEntity far = loaded(level, s.other);
            if (far == null || far.span(s.otherNode, worldPosition, s.node) == null) {
                removeSpan(s.node, s.other, s.otherNode);
            }
        }
    }

    private void updateHeat(Span span, SpanState st) {
        if (st.heatQueue > 0) st.temperature += st.heatQueue;
        if (st.temperature >= SpanState.MELT_TEMP) {
            burn(span);
            return;
        }
        if (st.temperature <= SpanState.DEFAULT_TEMP) return;
        if (span.insulated() && st.temperature >= SpanState.INSULATION_MELT_TEMP && level.random.nextFloat() < 0.1f) {
            st.heatQueue = 0;
            uninsulate(span);
            return;
        }
        if (st.heatQueue <= 0) {
            st.temperature = (int) (st.temperature - Math.pow(st.temperature - SpanState.DEFAULT_TEMP, 0.35f));
        }
        st.heatQueue = 0;
    }

    private void burn(Span span) {
        removeSpan(span.node, span.other, span.otherNode);
        PylonBlockEntity far = loaded(level, span.other);
        if (far != null) far.removeSpan(span.otherNode, worldPosition, span.node);
        if (level instanceof ServerLevel server) {
            for (int i = 1; i < 8; i++) {
                Vec3 p = span.point(worldPosition, i / 8f);
                server.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y, p.z, 2, 0.1, 0.1, 0.1, 0.02);
            }
            Vec3 mid = span.point(worldPosition, 0.5f);
            server.playSound(null, mid.x, mid.y, mid.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1f, 1f);
        }
    }

    private void uninsulate(Span span) {
        CableBlock bare = GTMaterialBlocks.CABLE_BLOCKS
                .get(span.wire.pipeType.getUninsulated().getTagPrefix().value(), span.wire.material).get();
        replaceSpan(span, span.withWire(bare));
        PylonBlockEntity far = loaded(level, span.other);
        if (far != null) {
            Span back = far.span(span.otherNode, worldPosition, span.node);
            if (back != null) far.replaceSpan(back, back.withWire(bare));
        }
    }

    /** GT {@code CableBlock#entityInside}, hit-tested against the span curve. */
    private void zap(Span span, SpanState st) {
        long voltage = st.liveVoltage(level);
        if (voltage <= 0) return;
        double amperage = st.averageAmperage.getAverage(level);
        if (amperage <= 0) return;
        float damage = (float) ((GTUtil.getTierByVoltage(voltage) + 1) * amperage * 4);
        int segments = Math.max(4, span.length);
        Vec3 a = span.point(worldPosition, 0), b = span.point(worldPosition, 1);
        AABB box = new AABB(a, b).expandTowards(0, -span.sag(), 0).inflate(ZAP_REACH + 0.5);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
            AABB hit = e.getBoundingBox().inflate(ZAP_REACH);
            Vec3 prev = a;
            for (int i = 1; i <= segments; i++) {
                Vec3 next = span.point(worldPosition, (float) i / segments);
                if (hit.contains(prev) || hit.clip(prev, next).isPresent()) {
                    HitRouter.apply(level, e,
                            () -> e.hurt(level.damageSources().source(GTDamageTypes.ELECTRIC), damage));
                    break;
                }
                prev = next;
            }
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) PowerLineNet.invalidate(server);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel server) PowerLineNet.invalidate(server);
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level instanceof ServerLevel server) PowerLineNet.invalidate(server);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (Span s : spans) list.add(s.save());
        tag.put("spans", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ListTag list = tag.getList("spans", Tag.TAG_COMPOUND);
        List<Span> loaded = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            Span s = Span.load(t, worldPosition,
                    span(t.getInt("node"), BlockPos.of(t.getLong("other")), t.getInt("otherNode")));
            if (s != null) loaded.add(s);
        }
        spans = List.copyOf(loaded);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider registries) {
        super.onDataPacket(net, pkt, registries);
        if (level != null && level.isClientSide) PowerLinesClient.refresh(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        if (level != null && level.isClientSide) PowerLinesClient.refresh(this);
    }

    private long inputVoltage(int nodes) {
        long v = 0;
        for (Span s : spans) if ((nodes >> s.node & 1) != 0) v = Math.max(v, s.voltage);
        return v;
    }

    private long inputAmperage(int nodes) {
        long a = 0;
        for (Span s : spans) if ((nodes >> s.node & 1) != 0) a = Math.max(a, s.amperage);
        return a;
    }

    private final class Inlet implements IEnergyContainer {

        private final Port port;

        private Inlet(Port port) {
            this.port = port;
        }

        @Override
        public long acceptEnergyFromNetwork(@Nullable Direction side, long voltage, long amperage) {
            if (!(level instanceof ServerLevel server)) return 0;
            return PowerLineNet.of(server).transfer(worldPosition, port, voltage, amperage);
        }

        @Override
        public boolean inputsEnergy(Direction side) {
            return true;
        }

        @Override
        public boolean outputsEnergy(Direction side) {
            return true;
        }

        @Override
        public long changeEnergy(long energyToAdd) {
            long v = getInputVoltage(), a = getInputAmperage();
            if (v == 0 || a == 0) return 0;
            return acceptEnergyFromNetwork(null, energyToAdd / a, energyToAdd / v) * v;
        }

        @Override
        public long getEnergyCanBeInserted() {
            return getEnergyCapacity();
        }

        @Override
        public long getEnergyStored() {
            return 0;
        }

        @Override
        public long getEnergyCapacity() {
            return getInputVoltage() * getInputAmperage();
        }

        @Override
        public long getInputAmperage() {
            return inputAmperage(port.nodes);
        }

        @Override
        public long getInputVoltage() {
            return inputVoltage(port.nodes);
        }

        @Override
        public boolean isOneProbeHidden() {
            return true;
        }
    }
}
