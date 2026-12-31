package com.norwood.wfcore.common.machine;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationProvider;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationReceiver;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.MaintenanceHatchPartMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.misc.EnergyContainerList;
import com.gregtechceu.gtceu.api.transfer.item.CustomItemStackHandler;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.utils.GTUtil;

import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;

import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;


import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.radar.DeepRumble;
import com.norwood.wfcore.radar.RadarClustering;
import com.norwood.wfcore.radar.RadarFinds;
import com.norwood.wfcore.radar.RadarGui;
import com.norwood.wfcore.radar.RadarProfile;
import com.norwood.wfcore.radar.RadarDataStick;
import com.norwood.wfcore.radar.RadarSession;
import com.norwood.wfcore.radar.data.RadarScanData;
import com.norwood.wfcore.radar.math.ClusterData;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.sensor.client.MotorLoop;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Radar multiblock controller. Snapshots online players + registered machines, runs DBSCAN to find bases,
 * and writes the scan UUID onto a data stick for the printer to read back. Scanning is gated on computation:
 * the radar needs a Computation Data Reception hatch fed (over an optical pipe) by a server rack, and stalls
 * without burning energy when the CWU runs short. {@link RadarProfile#deepScanner} drops the stick, session and
 * computation; its finds only reach the PDA map.
 */
public class RadarMachine extends MultiblockControllerMachine
                          implements IMuiMachine, IOpticalComputationReceiver {

    private static final double SCAN_TIER_FACTOR = 0.8;
    private static final int MASK_REFRESH = 20;
    /** Ticks a scan survives without a calibrator: a structure may re-form when its chunks load. */
    private static final int MISSING_GRACE = 100;
    /** Relay dishes on the tower. */
    private static final int RELAYS = 3;

    protected final RadarProfile profile;

    @SaveField
    protected final NotifiableItemStackHandler dataStickInv;
    @SaveField
    @SyncToClient
    protected int scanProgress;
    @SaveField
    @SyncToClient
    protected boolean isActive;
    @SaveField
    @SyncToClient
    protected boolean finished;
    @SyncToClient
    protected boolean animAdvancing = true;
    @SyncToClient
    protected boolean computationReady;
    @SyncToClient
    protected int availableCWUt;

    /** Packed (x, z) calibrator target points for the current scan session; empty when no session. */
    @SaveField
    @SyncToClient
    protected long[] sessionTargets = new long[0];
    /** Game time the session began; calibrators placed earlier do not count. */
    @SaveField
    private long sessionSince;
    /** Authoritative session size (primitive int always syncs; drives client button/gate logic). */
    @SaveField
    @SyncToClient
    protected int sessionTargetCount;
    /** Bit i set when a calibrator is in position for {@code sessionTargets[i]}. */
    @SaveField
    @SyncToClient
    protected int sessionPlacedMask;
    /** 0 = none, 1 = last initiate refused (a target couldn't fit inside the world border). */
    @SyncToClient
    protected int sessionError;

    @Nullable
    protected EnergyContainerList energyContainer;
    @Nullable
    protected IOpticalComputationProvider computationProvider;
    /** The structure's maintenance hatch part, gathered on form; scanning stalls while it has problems. */
    @Nullable
    protected MaintenanceHatchPartMachine maintenance;
    @Nullable
    protected TickableSubscription tickSub;
    @Nullable
    protected UUID lastScan;
    /** The clustering under way. Not saved: a scan resumed from disk clusters again. */
    @Nullable
    private UUID pending;
    /** Set together with {@link #lastScan}. */
    @Nullable
    private List<ClusterData> found;
    private int rumbleIn, missing;
    @SyncToClient
    protected int voltageTier = -1;
    @SyncToClient
    protected boolean powered;
    private transient String lastTickLog = "";
    private float turned, rate;
    private double turnedAt, relaysAt;
    private final float[] relays = new float[RELAYS];

    public RadarMachine(BlockEntityCreationInfo info) {
        this(info, RadarProfile.RADAR);
    }

    public RadarMachine(BlockEntityCreationInfo info, RadarProfile profile) {
        super(info);
        this.profile = profile;
        this.dataStickInv = attachTrait(new NotifiableItemStackHandler(1, IO.IN)
                .setFilter(stack -> !profile.deepScanner && isDataItem(stack)));
    }

    private static boolean isDataItem(ItemStack stack) {
        return stack.is(GTItems.TOOL_DATA_STICK.asItem()) || stack.is(GTItems.TOOL_DATA_ORB.asItem()) ||
                stack.is(GTItems.TOOL_DATA_MODULE.asItem());
    }

    //////////////////// structure lifecycle ////////////////////

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        List<IEnergyContainer> containers = new ArrayList<>();
        this.computationProvider = null;
        this.maintenance = null;
        for (MultiblockPartMachine part : getParts()) {
            if (part instanceof MaintenanceHatchPartMachine maintenanceMachine) {
                this.maintenance = maintenanceMachine;
            }
            // 8.0.0 dropped GTCapability's Forge LazyOptional wrappers and the machine/holder split; the
            // capability is now looked up by position through GTCapabilityHelper.
            IOpticalComputationProvider provider = GTCapabilityHelper.getOpticalComputationProvider(
                    getLevel(), part.self().getBlockPos(), null);
            if (provider != null) {
                this.computationProvider = provider;
            }
            for (var handlerList : part.getRecipeHandlers()) {
                if (!handlerList.isValid(IO.IN)) {
                    continue;
                }
                handlerList.getCapability(EURecipeCapability.CAP).stream()
                        .filter(IEnergyContainer.class::isInstance)
                        .map(IEnergyContainer.class::cast)
                        .forEach(containers::add);
            }
        }
        this.energyContainer = new EnergyContainerList(containers);
        setVoltageTier(GTUtil.getTierByVoltage(energyContainer.getInputVoltage()));
        if (!isRemote()) {
            tickSub = subscribeServerTick(tickSub, this::tickRadar);
        }
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        this.energyContainer = null;
        this.computationProvider = null;
        this.maintenance = null;
        setActive(false);
        setScanProgress(0);
        lastScan = null;
        found = null;
        pending = null;
        setComputationReady(false);
        this.availableCWUt = 0;
        setPowered(false);
        if (tickSub != null) {
            tickSub.unsubscribe();
            tickSub = null;
        }
    }

    //////////////////// scan logic ////////////////////

    protected void tickRadar() {
        if (isRemote() || !isFormed()) {
            return;
        }
        if (getOffsetTimer() % 10 == 0) {
            int avail = requestCWU(true);
            this.availableCWUt = avail;
            setComputationReady(avail >= getRequiredCWUt());
            setPowered(drainEnergy(true));
        }
        if (getOffsetTimer() % MASK_REFRESH == 0 && hasSession()) {
            refreshPlacedMask();
            missing = isActive && !allCalibratorsPlaced() ? missing + MASK_REFRESH : 0;
            if (missing > MISSING_GRACE) {
                tickLog("ABORTED: calibrator gone");
                missing = 0;
                stopScan();
            }
        }
        if (!isActive) {
            setAnimAdvancing(true); // idle loops freely
            return;
        }
        if (pending == null) {
            cluster((ServerLevel) getLevel());
        }
        int targetTicks = getScanDurationTicks();
        if (hasMaintenanceProblems()) {
            setAnimAdvancing(false); // maintenance problems freeze the dish until the hatch is serviced
            tickLog("STALLED: maintenance required");
            return;
        }
        if (!drainEnergy(true)) {
            setAnimAdvancing(false); // power loss mid-scan: freeze the dish where it is
            tickLog("STALLED: not enough energy (need " + drawPerTick()
                    + ", stored " + (energyContainer == null ? "n/a" : energyContainer.getEnergyStored()) + ")");
            return;
        }
        if (!hasComputation()) {
            setAnimAdvancing(false); // not enough CWU: stall without burning energy
            tickLog("STALLED: not enough CWU (need " + getRequiredCWUt() + ", avail " + requestCWU(true) + ")");
            return;
        }
        drainEnergy(false);
        requestCWU(false);
        if (maintenance != null) {
            maintenance.calculateMaintenance(); // accrue active time -> random problems over a long scan
        }
        setAnimAdvancing(true); // powered and scanning: keep spinning
        tickLog("scanning");
        if (profile.deepScanner) {
            tickRumble((ServerLevel) getLevel());
        }

        if (scanProgress <= targetTicks) {
            if (++scanProgress % 20 == 0) {
                syncDataHolder.markClientSyncFieldDirty("scanProgress");
            }
        }
        if (scanProgress >= targetTicks) {
            if (lastScan != null) {
                completeScan();
            } else {
                scanProgress = targetTicks - 1; // wait for the async clustering to finish
            }
        }
    }

    private void tickRumble(ServerLevel level) {
        if (rumbleIn == 0) {
            rumbleIn = level.random.nextIntBetweenInclusive(DeepRumble.MIN_GAP, DeepRumble.MAX_GAP);
        }
        if (--rumbleIn == 0) {
            DeepRumble.send(level, getBlockPos(), profile);
        }
    }

    private void setActive(boolean active) {
        if (isActive != active) {
            isActive = active;
            syncDataHolder.markClientSyncFieldDirty("isActive");
            ControllerFront.show(this, active, false);
        }
    }

    private void setFinished(boolean done) {
        if (finished != done) {
            finished = done;
            syncDataHolder.markClientSyncFieldDirty("finished");
        }
    }

    private void setScanProgress(int progress) {
        if (scanProgress != progress) {
            scanProgress = progress;
            syncDataHolder.markClientSyncFieldDirty("scanProgress");
        }
    }

    private void setAnimAdvancing(boolean advancing) {
        ControllerFront.show(this, isActive, !advancing);
        if (animAdvancing != advancing) {
            animAdvancing = advancing;
            syncDataHolder.markClientSyncFieldDirty("animAdvancing");
        }
    }

    private void setComputationReady(boolean ready) {
        if (computationReady != ready) {
            computationReady = ready;
            syncDataHolder.markClientSyncFieldDirty("computationReady");
        }
    }

    private void setPowered(boolean has) {
        if (powered != has) {
            powered = has;
            syncDataHolder.markClientSyncFieldDirty("powered");
        }
    }

    private void setVoltageTier(int tier) {
        if (voltageTier != tier) {
            voltageTier = tier;
            syncDataHolder.markClientSyncFieldDirty("voltageTier");
        }
    }

    private void tickLog(String msg) {
        if (!msg.equals(lastTickLog)) {
            lastTickLog = msg;
            WFCore.LOGGER.info("[Radar@{}] tick: {} (progress {}/{})", getBlockPos(), msg, scanProgress,
                    getScanDurationTicks());
        }
    }

    protected boolean drainEnergy(boolean simulate) {
        if (energyContainer == null) {
            return false;
        }
        long energyToDrain = drawPerTick();
        long result = energyContainer.getEnergyStored() - energyToDrain;
        if (result >= 0L && result <= energyContainer.getEnergyCapacity()) {
            if (!simulate) {
                energyContainer.removeEnergy(energyToDrain);
            }
            return true;
        }
        return false;
    }

    private long drawPerTick() {
        return GTValues.VA[profile.deepScanner ? profile.minTier() : Math.max(profile.minTier(), voltageTier)];
    }

    public int getRequiredCWUt() {
        return profile.baseCWUt() << (2 * Math.max(0, voltageTier - profile.minTier() - 1));
    }

    private int requestCWU(boolean simulate) {
        return computationProvider == null ? 0 : computationProvider.requestCWUt(getRequiredCWUt(), simulate);
    }

    public boolean hasComputation() {
        return requestCWU(true) >= getRequiredCWUt();
    }

    public boolean hasMaintenanceProblems() {
        return maintenance != null && maintenance.hasMaintenanceProblems();
    }

    @Override
    public IOpticalComputationProvider getComputationProvider() {
        return computationProvider;
    }

    public void startScan() {
        if (!canScan() || !(getLevel() instanceof ServerLevel serverLevel)) {
            WFCore.LOGGER.info("[Radar@{}] startScan aborted: canScan={} isServerLevel={}",
                    getBlockPos(), canScan(), getLevel() instanceof ServerLevel);
            return;
        }
        setActive(true);
        setFinished(false);
        setScanProgress(0);
        lastScan = null;
        found = null;
        WFCore.LOGGER.info("[Radar@{}] startScan OK: isActive=true, scanDuration={} ticks, kicking off DBSCAN",
                getBlockPos(), getScanDurationTicks());
        cluster(serverLevel);
    }

    private void cluster(ServerLevel level) {
        UUID id = UUID.randomUUID();
        pending = id;
        RadarClustering.scan(level, profile, getBlockPos())
                .thenAcceptAsync(clusters -> {
                    if (id.equals(pending)) {
                        if (!profile.deepScanner) {
                            RadarScanData.get(level).addScan(id, clusters);
                        }
                        lastScan = id;
                        found = clusters;
                    }
                }, level.getServer())
                .exceptionallyAsync(ex -> {
                    WFCore.LOGGER.error("Radar DBSCAN failed", ex);
                    if (id.equals(pending)) {
                        stopScan();
                    }
                    return null;
                }, level.getServer());
    }

    /** Cancel a running scan and return the radar to idle without writing anything to the data stick. */
    public void stopScan() {
        WFCore.LOGGER.info("[Radar@{}] stopScan: isActive {}->false, progress {}", getBlockPos(), isActive, scanProgress);
        setActive(false);
        setScanProgress(0);
        setFinished(false);
        lastScan = null;
        found = null;
        pending = null;
        setAnimAdvancing(true);
    }

    protected void completeScan() {
        setActive(false);
        setScanProgress(0);
        ItemStack stick = dataStickInv.getStackInSlot(0);
        if (getLevel() instanceof ServerLevel level && found != null) {
            RadarFinds.get(level).record(level, getBlockPos(), getOwnerUUID(), profile, found);
        }
        if (!profile.deepScanner && !stick.isEmpty() && lastScan != null
                && getLevel() instanceof ServerLevel serverLevel) {
            // The scan id is a data component now; RadarDataStick owns the accessor.
            UUID previous = RadarDataStick.readScan(stick);
            if (previous != null) {
                RadarScanData.get(serverLevel).removeScan(previous);
            }
            RadarDataStick.writeScan(stick, lastScan);
        }
        clearSession();
        setFinished(true);
        lastScan = null;
        found = null;
        pending = null;
    }

    public boolean canScan() {
        return isFormed() && !isActive && voltageTier >= profile.minTier() && isSited() &&
                !hasMaintenanceProblems() && (profile.deepScanner || hasDataStick() && allCalibratorsPlaced()) &&
                drainEnergy(true) && hasComputation();
    }

    public int getCalibratorCount() {
        return profile.calibBaseCount() + Math.max(0, voltageTier - profile.minTier());
    }

    public boolean hasSession() {
        return sessionTargetCount > 0;
    }

    private static int fullMask(int n) {
        return n >= 32 ? -1 : (1 << n) - 1;
    }

    public boolean allCalibratorsPlaced() {
        return sessionTargetCount > 0 && (sessionPlacedMask & fullMask(sessionTargetCount)) == fullMask(sessionTargetCount);
    }

    public void initiateSession() {
        if (profile.deepScanner || isActive || voltageTier < profile.minTier()
                || !(getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        long[] targets = RadarSession.generate(serverLevel, getBlockPos(), getCalibratorCount(), profile);
        if (targets == null) {
            sessionError = 1;
            clearSession();
            WFCore.LOGGER.info("[Radar@{}] session refused: a calibrator target can't fit inside the world border",
                    getBlockPos());
            return;
        }
        sessionError = 0;
        setFinished(false);
        sessionSince = serverLevel.getGameTime();
        setSession(targets);
        refreshPlacedMask();
        WFCore.LOGGER.info("[Radar@{}] session initiated: {} calibrator target(s)", getBlockPos(), targets.length);
    }

    public void cancelSession() {
        clearSession();
        sessionError = 0;
    }

    private void clearSession() {
        if (hasSession()) {
            setSession(new long[0]);
            setPlacedMask(0);
        }
    }

    private void setSession(long[] targets) {
        sessionTargets = targets;
        sessionTargetCount = targets.length;
        syncDataHolder.markClientSyncFieldDirty("sessionTargets");
        syncDataHolder.markClientSyncFieldDirty("sessionTargetCount");
    }

    private void setPlacedMask(int mask) {
        if (sessionPlacedMask != mask) {
            sessionPlacedMask = mask;
            syncDataHolder.markClientSyncFieldDirty("sessionPlacedMask");
        }
    }

    private void refreshPlacedMask() {
        if (hasSession() && getLevel() instanceof ServerLevel serverLevel) {
            setPlacedMask(RadarSession.placedMask(serverLevel, sessionTargets, profile.calibTolerance(), sessionSince));
        }
    }

    public boolean hasDataStick() {
        return !dataStickInv.getStackInSlot(0).isEmpty();
    }

    public boolean isScanning() {
        return isActive;
    }

    public boolean isFinished() {
        return finished;
    }

    public boolean isPowered() {
        return powered;
    }

    public boolean isComputationReady() {
        return computationReady;
    }

    public boolean isAnimAdvancing() {
        return animAdvancing;
    }

    //////////////////// antenna, client ////////////////////

    /** Degrees a tick; share of it while not scanning; share gained or lost a tick. */
    private static final float TURN = 1.5F, IDLE = 0.3F, SPIN_UP = 0.008F, RELAY_TURN = 0.8F;

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        if (!profile.deepScanner) {
            turn(getLevel().getGameTime());
            MotorLoop.keep(this, WFSounds.SENSOR_RADAR_MOTOR.get(), 12, 5, 2, () -> rate);
        }
    }

    /** Turns the antenna on to {@code now}; degrees. */
    public float turn(double now) {
        float passed = (float) Math.clamp(now - turnedAt, 0, 20);
        turnedAt = Math.max(turnedAt, now);
        rate = Mth.approach(rate, !powered ? 0 : !isActive ? IDLE : animAdvancing ? 1 : 0, SPIN_UP * passed);
        turned = (turned + rate * TURN * passed) % 360;
        return turned;
    }

    /** Client only: relay dishes towards their calibrators. @return degrees clockwise from the front */
    public float[] aimRelays(double now) {
        float passed = (float) Math.clamp(now - relaysAt, 0, 20);
        relaysAt = now;
        for (int i = 0; powered && i < RELAYS && i < sessionTargets.length; i++) {
            double dx = RadarSession.unpackX(sessionTargets[i]) - getBlockPos().getX(), dz = RadarSession.unpackZ(sessionTargets[i]) - getBlockPos().getZ();
            float to = (float) Math.toDegrees(Math.atan2(dx, -dz)) - 180 - getFrontFacing().toYRot();
            relays[i] = Mth.approachDegrees(relays[i], to, RELAY_TURN * passed);
        }
        return relays;
    }

    private boolean isSited() {
        return !profile.needsSky || (isCorrectY() && hasSkylightAccess());
    }

    private boolean isCorrectY() {
        return getBlockPos().getY() >= 100;
    }

    private boolean hasSkylightAccess() {
        if (getLevel() == null) {
            return false;
        }
        BlockPos check = getBlockPos().above(35);
        int top = getLevel().getHeight(Heightmap.Types.WORLD_SURFACE, check.getX(), check.getZ());
        return top <= check.getY() + 35;
    }

    public int getScanDurationTicks() {
        if (voltageTier < profile.minTier()) {
            return Integer.MAX_VALUE; // won't scan (see canScan)
        }
        if (profile.deepScanner) {
            return profile.scanTicks();
        }
        // x0.8/tier, not GT's x0.5 overclock: high-voltage scans stay long.
        double ticks = profile.scanTicks() * Math.pow(SCAN_TIER_FACTOR, voltageTier - profile.minTier());
        return (int) Math.round(ticks);
    }

    public double getProgressPercent() {
        int target = getScanDurationTicks();
        return target <= 0 ? 0 : ((double) scanProgress / target) * 100.0;
    }

    public long getEnergyDrawPerTick() {
        return voltageTier < profile.minTier() ? 0 : drawPerTick();
    }

    public long getTotalEnergyCost() {
        return getEnergyDrawPerTick() * getScanDurationTicks();
    }

    public long getTotalComputationCost() {
        return (long) getRequiredCWUt() * getScanDurationTicks();
    }

    //////////////////// UI ////////////////////

    @Override
    public ModularPanel<?> buildUI(PosGuiData data, PanelSyncManager syncManager, UISettings settings) {
        return RadarGui.build(this, syncManager);
    }

    public RadarProfile profile() {
        return profile;
    }

    public CustomItemStackHandler getStickStorage() {
        return dataStickInv.storage;
    }

    public long getBufferedEnergy() {
        return energyContainer == null ? 0 : energyContainer.getEnergyStored();
    }

    public long getEnergyBuffer() {
        return energyContainer == null ? 0 : energyContainer.getEnergyCapacity();
    }

    public int getAvailableCWUt() {
        return availableCWUt;
    }

    public int getScanProgress() {
        return scanProgress;
    }

    public long[] getSessionTargets() {
        return sessionTargets;
    }

    public int getSessionTargetCount() {
        return sessionTargetCount;
    }

    public boolean isPlaced(int target) {
        return (sessionPlacedMask & (1 << target)) != 0;
    }

    public int getPlacedCount() {
        return Integer.bitCount(sessionPlacedMask & fullMask(sessionTargetCount));
    }

    /** Server only: the maintenance hatch is unknown to the client. */
    public String statusKey() {
        if (!isFormed()) {
            return "incomplete";
        }
        if (profile.needsSky && !isCorrectY()) {
            return "too_low";
        }
        if (profile.needsSky && !hasSkylightAccess()) {
            return "no_sky";
        }
        if (voltageTier < profile.minTier()) {
            return "low_tier";
        }
        if (hasMaintenanceProblems()) {
            return "maintenance";
        }
        if (isActive) {
            return animAdvancing ? "scanning" : !powered ? "stalled_power" : "stalled_computing";
        }
        if (finished) {
            return profile.deepScanner ? "sent" : "saved";
        }
        if (!powered) {
            return "no_power";
        }
        if (profile.deepScanner) {
            return "ready";
        }
        if (!hasDataStick()) {
            return "insert_stick";
        }
        if (sessionError == 1) {
            return "no_room";
        }
        if (!hasSession()) {
            return "new_session";
        }
        if (!allCalibratorsPlaced()) {
            return "place_calibrators";
        }
        return computationReady ? "ready" : "no_computing";
    }

    public Component statusText(String key) {
        return Component.translatable("wfcore.gui.radar.status." + key, GTValues.VN[profile.minTier()],
                getRequiredCWUt());
    }

    /** One-line server-side state for {@code /wfcore_radar machine}. */
    public String describe() {
        StringBuilder targets = new StringBuilder();
        for (int i = 0; i < sessionTargets.length; i++) {
            targets.append(String.format(" %s(%d,%d)", (sessionPlacedMask & (1 << i)) != 0 ? "+" : "-",
                    RadarSession.unpackX(sessionTargets[i]), RadarSession.unpackZ(sessionTargets[i])));
        }
        StringBuilder scan = new StringBuilder();
        UUID stickScan = hasDataStick() ? RadarDataStick.readScan(dataStickInv.getStackInSlot(0)) : null;
        if (stickScan != null && getLevel() instanceof ServerLevel serverLevel
                && RadarScanData.get(serverLevel).hasScan(stickScan)) {
            for (var c : RadarScanData.get(serverLevel).getScan(stickScan)) {
                scan.append(String.format(" [(%d,%d) richness=%d players=%d]", c.centerPoint.getX(),
                        c.centerPoint.getZ(), c.clusterValue, c.playerPopulation));
            }
        }
        return String.format("%s formed=%b tier=%d active=%b progress=%d/%d finished=%b canScan=%b "
                        + "energy=%b cwu=%d/%d stick=%b status='%s' session=%d/%d%s stickScan=%s%s",
                profile.name, isFormed(), voltageTier, isActive, scanProgress, getScanDurationTicks(), finished,
                canScan(), drainEnergy(true), requestCWU(true), getRequiredCWUt(), hasDataStick(),
                statusText(statusKey()).getString(),
                Integer.bitCount(sessionPlacedMask & fullMask(sessionTargetCount)), sessionTargetCount, targets,
                stickScan, scan);
    }
}
