package com.norwood.wfcore.sensor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.misc.EnergyContainerList;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.machine.multiblock.part.MaintenanceHatchPartMachine;
import com.norwood.wfcore.common.machine.ControllerFront;
import com.wf.wflib.core.api.ChunkTicketOps;
import com.wf.wflib.recon.api.GridNode;
import com.wf.wflib.recon.api.HubIndex;
import com.wf.wflib.recon.api.NamedNode;
import com.wf.wflib.recon.api.ReconBound;
import com.wf.wflib.recon.api.ReconGrid;
import com.wf.wflib.recon.api.ReconNet;
import com.wf.wflib.recon.api.ReconOwners;
import com.wf.wflib.recon.api.SourceIds;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.jetbrains.annotations.Nullable;

/** A powered multiblock that carries a link of the wflib recon grid. */
public abstract class GridStationMachine extends MultiblockControllerMachine implements ReconBound, NamedNode {

    public enum Status {

        UNFORMED,
        MAINTENANCE,
        NO_POWER,
        NO_LINK,
        NO_WATER,
        STARTING,
        ONLINE;

        public boolean runs() {
            return this == STARTING || this == ONLINE;
        }
    }

    private static final int HUB_REFRESH = 40;
    /** Progress lost a tick while not running. */
    private static final int RETURN = 4;

    @SyncToClient
    private int status;
    /** Progress when {@link #status} last changed, and when that was. */
    @SyncToClient
    private int from;
    @SyncToClient
    private long since;
    @SyncToClient
    private int hops = -1;
    @SyncToClient
    private boolean holding;
    @SaveField
    private int progress;
    @SaveField
    private String boundId = "";
    @SaveField
    private String label = "";

    private long netId = ReconNet.UNAFFILIATED;
    private int hubRefresh;
    private boolean unloading;
    @Nullable
    private volatile GridNode node;
    @Nullable
    private EnergyContainerList energy;
    @Nullable
    private MaintenanceHatchPartMachine maintenance;
    @Nullable
    private TickableSubscription ticking;

    protected GridStationMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    /** Lang key part. */
    public abstract String kind();

    /** Ticks from a standstill to {@link Status#ONLINE}. */
    public abstract int getStartTicks();

    protected abstract double linkRange();

    protected abstract double linkMast();

    /** Lang key part while {@link Status#ONLINE}. */
    public String activity() {
        return "online";
    }

    /** EU a tick. */
    public long getDraw() {
        return GTValues.VA[GTValues.LV];
    }

    protected boolean isWet(ServerLevel level) {
        return true;
    }

    protected final long getStoredEnergy() {
        return energy == null ? 0 : energy.getEnergyStored();
    }

    protected void tickOnline(ServerLevel level) {}

    protected void tickBlind() {}

    public final Status getStatus() {
        return Status.values()[status];
    }

    /** 0 .. {@link #getStartTicks()}, both sides. */
    public final float getProgress(float partialTick) {
        float passed = getLevel().getGameTime() - since + partialTick;
        return getStatus().runs() ? Math.min(getStartTicks(), from + passed) : Math.max(0, from - RETURN * passed);
    }

    /** Relays to the hub; -1 = no route. */
    public final int getHops() {
        return hops;
    }

    /** Blocks it covers. */
    public abstract double getRange();

    /** A hub: other nodes look for a route to it. */
    protected boolean isRoot() {
        return false;
    }

    /** Keeps its own chunks loaded. */
    public final boolean isHolding() {
        return holding;
    }

    //////////////////// structure ////////////////////

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        List<IEnergyContainer> containers = new ArrayList<>();
        maintenance = null;
        for (MultiblockPartMachine part : getParts()) {
            if (part instanceof MaintenanceHatchPartMachine hatch) {
                maintenance = hatch;
            }
            for (var handlers : part.getRecipeHandlers()) {
                if (handlers.isValid(IO.IN)) {
                    handlers.getCapability(EURecipeCapability.CAP).stream().filter(IEnergyContainer.class::isInstance)
                            .map(IEnergyContainer.class::cast).forEach(containers::add);
                }
            }
        }
        energy = new EnergyContainerList(containers);
        if (!isRemote()) {
            ticking = subscribeServerTick(ticking, this::tick);
        }
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        energy = null;
        maintenance = null;
        if (ticking != null) {
            ticking.unsubscribe();
            ticking = null;
        }
        if (getLevel() instanceof ServerLevel level) {
            leave(level);
            StationChunks.get(level).drop(getBlockPos());
            progress = 0;
            setStatus(Status.UNFORMED);
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        unloading = true;
    }

    @Override
    public void onUnload() {
        if (getLevel() instanceof ServerLevel level) {
            leave(level);
            if (!unloading) {
                StationChunks.get(level).drop(getBlockPos());
            }
        }
        super.onUnload();
    }

    //////////////////// grid ////////////////////

    void tick() {
        if (!isFormed() || !(getLevel() instanceof ServerLevel level)) {
            return;
        }
        Status next = advance(level);
        progress = next.runs() ? Math.min(getStartTicks(), progress + 1) : Math.max(0, progress - RETURN);
        setStatus(next);
        if (next == Status.ONLINE) {
            work(level);
        } else {
            rest(level);
        }
    }

    protected void work(ServerLevel level) {
        tickOnline(level);
    }

    protected void rest(ServerLevel level) {
        tickBlind();
    }

    private Status advance(ServerLevel level) {
        boolean broken = maintenance != null && maintenance.hasMaintenanceProblems();
        if (broken || !drain()) {
            if (node != null) {
                leave(level);
                setHops(-1);
            }
            return broken ? Status.MAINTENANCE : Status.NO_POWER;
        }
        if (--hubRefresh <= 0) {
            hubRefresh = HUB_REFRESH;
            refile(level);
        }
        GridNode held = ReconNet.touchNode(level, node, getBlockPos(), netId, linkRange(), linkMast(), isRoot(), name());
        if (held != null) {
            node = held;
        } else {
            ChunkTicketOps.run(level, this::enlistNode);
            held = node;
        }
        if (isRoot()) {
            HubIndex.register(level, getBlockPos(), netId);
        }
        setHops(held == null ? -1 : held.hops());
        if (hops < 0) {
            return Status.NO_LINK;
        }
        if (hubRefresh == HUB_REFRESH) {
            hold(level);
        }
        if (!isWet(level)) {
            return Status.NO_WATER;
        }
        if (maintenance != null) {
            maintenance.calculateMaintenance();
        }
        return progress < getStartTicks() ? Status.STARTING : Status.ONLINE;
    }

    private boolean drain() {
        long draw = getDraw();
        if (energy == null || getStoredEnergy() < draw) {
            return false;
        }
        energy.removeEnergy(draw);
        return true;
    }

    private void enlistNode() {
        if (!isRemoved() && isFormed() && getLevel() instanceof ServerLevel level) {
            node = ReconNet.registerNode(level, getBlockPos(), netId, linkRange(), linkMast(), isRoot(), name());
        }
    }

    private void refile(ServerLevel level) {
        long net = findNet(level);
        if (net != netId) {
            leave(level);
            netId = net;
        }
    }

    protected long findNet(ServerLevel level) {
        UUID bound = boundNet();
        return bound != null ? SourceIds.of(bound) : HubIndex.netFor(level, getBlockPos(), linkRange() * ReconGrid.MAX_HOPS,
                ReconNet.netId(ReconOwners.owningAt(level, getBlockPos())));
    }

    protected void leave(ServerLevel level) {
        node = null;
        ReconNet.unregisterNode(level, getBlockPos(), netId);
    }

    private void hold(ServerLevel level) {
        StationChunks chunks = StationChunks.get(level);
        LongSet own = new LongOpenHashSet();
        own.add(ChunkPos.asLong(getBlockPos()));
        for (MultiblockPartMachine part : getParts()) {
            own.add(ChunkPos.asLong(part.getBlockPos()));
        }
        chunks.keep(level, getBlockPos(), netId, own);
        if (holding != chunks.holds(getBlockPos())) {
            holding = !holding;
            syncDataHolder.markClientSyncFieldDirty("holding");
        }
    }

    @Nullable
    protected final GridNode node() {
        return node;
    }

    private String name() {
        return label.isEmpty() ? kind() : label;
    }

    private void setHops(int value) {
        if (hops != value) {
            hops = value;
            syncDataHolder.markClientSyncFieldDirty("hops");
        }
    }

    private void setStatus(Status next) {
        if (status != next.ordinal()) {
            status = next.ordinal();
            ControllerFront.show(this, next.runs(), !next.runs() && next != Status.UNFORMED);
            from = progress;
            since = getLevel().getGameTime();
            syncDataHolder.markClientSyncFieldDirty("status");
            syncDataHolder.markClientSyncFieldDirty("from");
            syncDataHolder.markClientSyncFieldDirty("since");
        }
    }

    @Override
    public void rename(String name) {
        label = name;
        setChanged();
    }

    @Override
    public long netId() {
        return netId;
    }

    @Nullable
    @Override
    public UUID boundNet() {
        return boundId.isEmpty() ? null : UUID.fromString(boundId);
    }

    @Override
    public void bindNet(@Nullable UUID id) {
        boundId = id == null ? "" : id.toString();
        setChanged();
        if (getLevel() instanceof ServerLevel level) {
            refile(level);
            hubRefresh = HUB_REFRESH;
        }
    }
}
