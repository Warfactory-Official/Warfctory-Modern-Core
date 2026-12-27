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
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.utils.GTUtil;

import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.common.mui.GTGuiTextures;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.InteractionSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.value.sync.StringSyncValue;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;
import brachy.modularui.widgets.layout.Flow;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;

import com.norwood.wfcore.common.mui.WFMuiWidgets;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.AnimTransition;
import com.norwood.wfcore.client.render.gltf.IAnimatedMachine;
import com.norwood.wfcore.radar.RadarClustering;
import com.norwood.wfcore.radar.RadarProfile;
import com.norwood.wfcore.radar.RadarDataStick;
import com.norwood.wfcore.radar.RadarSession;
import com.norwood.wfcore.radar.data.RadarScanData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.phys.AABB;
import com.norwood.wfcore.client.render.mask.RenderMaskManager;

/**
 * Radar multiblock controller. Snapshots online players + registered machines, runs DBSCAN to find bases,
 * and writes the scan UUID onto a data stick for the printer to read back. Scanning is gated on computation:
 * the radar needs a Computation Data Reception hatch fed (over an optical pipe) by a server rack, and stalls
 * without burning energy when the CWU runs short.
 */
public class RadarMachine extends MultiblockControllerMachine
                          implements IMuiMachine, IOpticalComputationReceiver, IAnimatedMachine, IWideRenderBoundsMachine {

    private static final double SCAN_TIER_FACTOR = 0.8;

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
    @SyncToClient
    protected int voltageTier = -1;
    private transient String lastTickLog = "";

    public RadarMachine(BlockEntityCreationInfo info) {
        this(info, RadarProfile.RADAR);
    }

    public RadarMachine(BlockEntityCreationInfo info, RadarProfile profile) {
        super(info);
        this.profile = profile;
        this.dataStickInv = attachTrait(
                new NotifiableItemStackHandler(1, IO.IN).setFilter(RadarMachine::isDataItem));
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
        pending = null;
        this.computationReady = false;
        this.availableCWUt = 0;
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
            this.computationReady = avail >= getRequiredCWUt();
        }
        if (getOffsetTimer() % 20 == 0 && hasSession()) {
            refreshPlacedMask();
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
            tickLog("STALLED: not enough energy (need " + GTValues.VA[Math.max(profile.minTier(), voltageTier)]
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

    private void setActive(boolean active) {
        if (isActive != active) {
            isActive = active;
            syncDataHolder.markClientSyncFieldDirty("isActive");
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
        if (animAdvancing != advancing) {
            animAdvancing = advancing;
            syncDataHolder.markClientSyncFieldDirty("animAdvancing");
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
        long energyToDrain = GTValues.VA[Math.max(profile.minTier(), voltageTier)];
        long result = energyContainer.getEnergyStored() - energyToDrain;
        if (result >= 0L && result <= energyContainer.getEnergyCapacity()) {
            if (!simulate) {
                energyContainer.removeEnergy(energyToDrain);
            }
            return true;
        }
        return false;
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
                        RadarScanData.get(level).addScan(id, clusters);
                        lastScan = id;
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
        pending = null;
        setAnimAdvancing(true);
    }

    protected void completeScan() {
        setActive(false);
        setScanProgress(0);
        ItemStack stick = dataStickInv.getStackInSlot(0);
        if (!stick.isEmpty() && lastScan != null && getLevel() instanceof ServerLevel serverLevel) {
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
        pending = null;
    }

    public boolean canScan() {
        return isFormed() && !isActive && voltageTier >= profile.minTier() && hasDataStick() && isSited() &&
                !hasMaintenanceProblems() && allCalibratorsPlaced() &&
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
        if (isActive || voltageTier < profile.minTier() || !(getLevel() instanceof ServerLevel serverLevel)) {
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
            setPlacedMask(RadarSession.placedMask(serverLevel, sessionTargets, profile.calibTolerance()));
        }
    }

    public boolean hasDataStick() {
        return !dataStickInv.getStackInSlot(0).isEmpty();
    }

    public boolean isScanning() {
        return isActive;
    }

    public boolean isAnimAdvancing() {
        return animAdvancing;
    }

    //////////////////// animated model (drawn by GemRenderMachineVisual) ////////////////////

    @Override
    public String getAnimState() {
        return isScanning() ? "running" : "idle";
    }

    @Override
    public boolean isAnimationRunning() {
        return isAnimAdvancing();
    }

    @Override
    public AnimTransition getAnimTransition(String from, String to) {
        // spin up instantly, but play the dish's rotation out to its loop end before settling to idle
        return "running".equals(to) ? AnimTransition.SNAP : AnimTransition.FINISH_LOOP;
    }

    @Override
    public Vec3 getModelTransform() {
        return switch (getFrontFacing()) {
            case WEST -> new Vec3(-4.5, 10, 0.5);
            case EAST -> new Vec3(5.5, 10, 0.5);
            case NORTH -> new Vec3(0.5, 10, -4.5);
            case SOUTH -> new Vec3(0.5, 10, 5.5);
            default -> Vec3.ZERO;
        };
    }

    @Override
    public Vec3 getModelScale() {
        return new Vec3(1.25, 1.25, 1.25);
    }

    @Override
    public boolean shouldRenderModel() {
        return isFormed();
    }

    /**
     * The upper dish/tower blocks (structure layers >= 22) the GLTF model visually replaces. Computed
     * client-side from the controller position + facing and {@link RadarStructure#AISLES}; fully
     * deterministic, so no server sync is needed. Offsets are laid out along the same relative directions
     * the pattern is built with ({@code start(FRONT, UP, RIGHT)}).
     */
    @Override
    public Collection<BlockPos> getHiddenBlocks() {
        final int animatedLayer = 22;
        String[][] aisles = RadarStructure.AISLES;

        int cChar = -1, cString = -1, cAisle = -1;
        outer:
        for (int a = 0; a < aisles.length; a++) {
            for (int s = 0; s < aisles[a].length; s++) {
                int idx = aisles[a][s].indexOf('A');
                if (idx >= 0) {
                    cAisle = a;
                    cString = s;
                    cChar = idx;
                    break outer;
                }
            }
        }
        if (cChar < 0) {
            return List.of();
        }

        Direction front = getFrontFacing();
        Direction up = getUpwardsFacing();
        boolean flipped = isFlipped();
        Direction charDir = RelativeDirection.FRONT.getRelativeFacing(front, up, flipped);
        Direction stringDir = RelativeDirection.UP.getRelativeFacing(front, up, flipped);
        Direction aisleDir = RelativeDirection.RIGHT.getRelativeFacing(front, up, flipped);

        BlockPos controller = getBlockPos();
        List<BlockPos> hidden = new ArrayList<>();
        for (int a = 0; a < aisles.length; a++) {
            for (int s = animatedLayer; s < aisles[a].length; s++) {
                String layer = aisles[a][s];
                for (int c = 0; c < layer.length(); c++) {
                    char ch = layer.charAt(c);
                    if (ch == ' ' || ch == 'A') {
                        continue;
                    }
                    hidden.add(controller
                            .relative(charDir, c - cChar)
                            .relative(stringDir, s - cString)
                            .relative(aisleDir, a - cAisle));
                }
            }
        }
        return hidden;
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
        // x0.8/tier, not GT's x0.5 overclock: high-voltage scans stay long.
        double ticks = profile.scanTicks() * Math.pow(SCAN_TIER_FACTOR, voltageTier - profile.minTier());
        return (int) Math.round(ticks);
    }

    public double getProgressPercent() {
        int target = getScanDurationTicks();
        return target <= 0 ? 0 : ((double) scanProgress / target) * 100.0;
    }


    public long getEnergyDrawPerTick() {
        return voltageTier < profile.minTier() ? 0 : GTValues.VA[voltageTier];
    }


    public long getTotalEnergyCost() {
        return getEnergyDrawPerTick() * getScanDurationTicks();
    }

    public long getTotalComputationCost() {
        return (long) getRequiredCWUt() * getScanDurationTicks();
    }

    private boolean canPreviewCost() {
        return isFormed() && voltageTier >= profile.minTier() && getScanDurationTicks() != Integer.MAX_VALUE;
    }
    private static String compact(long v) {
        if (v < 1_000L) {
            return Long.toString(v);
        }
        if (v < 1_000_000L) {
            return String.format("%.1fk", v / 1_000.0);
        }
        if (v < 1_000_000_000L) {
            return String.format("%.1fM", v / 1_000_000.0);
        }
        return String.format("%.1fG", v / 1_000_000_000.0);
    }

    private String getScanHeaderText() {
        if (!canPreviewCost()) {
            return "";
        }
        int secs = getScanDurationTicks() / 20;
        return String.format("§8Full scan ~%dm %02ds:", secs / 60, secs % 60);
    }

    private String getPowerText() {
        if (!canPreviewCost()) {
            return "";
        }
        return String.format("§7Power: §f%,d EU/t §8(%s)", getEnergyDrawPerTick(), compact(getTotalEnergyCost()));
    }

    private String getComputeText() {
        if (!canPreviewCost()) {
            return "";
        }
        return String.format("§7Compute: §f%d CWU/t §8(%s)", getRequiredCWUt(), compact(getTotalComputationCost()));
    }

    //////////////////// UI ////////////////////

    // The LDLib FancyUI tooltip panel that this used to feed (attachTooltips/TooltipsPanel, and the parts'
    // attachFancyTooltipsToController) does not exist in GregTech 8.0.0 — the whole api.gui.fancy package
    // went with IFancyUIMachine. The maintenance hatch now surfaces its own status through the panel
    // builder's trait configurators, which MachineUIPanelBuilder adds by default, so nothing replaces this.

    /** The session list is capped by sessionPlacedMask being an int, so 32 rows always covers it. */
    private static final int MAX_SESSION_LINES = 32;

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager,
                            UISettings settings) {
        StringSyncValue primaryLabel = syncManager.getOrCreateSyncHandler("primaryLabel", StringSyncValue.class,
                () -> new StringSyncValue(this::getPrimaryButtonText));
        StringSyncValue secondaryLabel = syncManager.getOrCreateSyncHandler("secondaryLabel", StringSyncValue.class,
                () -> new StringSyncValue(this::getSecondaryButtonText));

        mainWidget.child(Flow.column()
                .coverChildren()
                .childPadding(2)
                .margin(4, 2)
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)))
                .child(Flow.row()
                        .coverChildren()
                        .childPadding(4)
                        .child(new ButtonWidget<>()
                                .size(78, 18)
                                .background(GTGuiTextures.BUTTON)
                                .overlay(Text.dynamic(() -> Component.literal(primaryLabel.getValue())))
                                .syncHandler(new InteractionSyncHandler()
                                        .setOnMousePressed(button -> onPrimaryClick())))
                        .child(new ButtonWidget<>()
                                .size(76, 18)
                                .background(GTGuiTextures.BUTTON)
                                .overlay(Text.dynamic(() -> Component.literal(secondaryLabel.getValue())))
                                .syncHandler(new InteractionSyncHandler()
                                        .setOnMousePressed(button -> onSecondaryClick())))
                        // Pulling the stick mid-scan would strand the scan with nowhere to write, so the
                        // slot refuses pickup while active, as the LDLib SlotWidget did.
                        .child(new ItemSlot()
                                .slot(new ModularSlot(dataStickInv.storage, 0) {

                                    @Override
                                    public boolean mayPickup(Player player) {
                                        return !isActive && super.mayPickup(player);
                                    }
                                }.singletonSlotGroup(0))
                                .background(GTGuiTextures.SLOT))));
    }

    /**
     * The scrollable status readout: status line, scan progress, and the session's target list.
     *
     * <p>
     * The status line is synced as a finished string rather than recomputed on the client, because
     * {@link #hasMaintenanceProblems()} reads the maintenance hatch part, which is only resolved on the
     * server — the client's copy is always null and would silently report "no problems". Everything else
     * here derives from {@code @SyncToClient} fields or from config, so it is computed in place.
     */
    @Override
    public List<IWidget> getWidgetsForDisplay(PanelSyncManager syncManager) {
        List<IWidget> widgets = super.getWidgetsForDisplay(syncManager);
        StringSyncValue statusText = syncManager.getOrCreateSyncHandler("statusText", StringSyncValue.class,
                () -> new StringSyncValue(this::getStatusText));

        widgets.add(Text.lang("wfcore.machine." + profile.name + ".name").asWidget());
        widgets.add(Text.dynamic(() -> Component.literal(statusText.getValue())).asWidget());
        widgets.add(WFMuiWidgets.conditionalLine(() -> isActive,
                () -> Component.literal(getProgressText())));

        widgets.add(WFMuiWidgets.conditionalLine(this::hasSession,
                () -> Component.translatable("wfcore.gui.radar.calibrators_progress",
                        Integer.bitCount(sessionPlacedMask & fullMask(sessionTargetCount)), sessionTargetCount)));
        for (int i = 0; i < MAX_SESSION_LINES; i++) {
            final int index = i;
            widgets.add(WFMuiWidgets.conditionalLine(() -> hasSession() && index < sessionTargetCount,
                    () -> targetLine(index)));
        }

        widgets.add(WFMuiWidgets.conditionalLine(() -> !isActive && !finished && canPreviewCost(),
                () -> Component.literal(getScanHeaderText())));
        widgets.add(WFMuiWidgets.conditionalLine(() -> !isActive && !finished && canPreviewCost(),
                () -> Component.literal(getPowerText())));
        widgets.add(WFMuiWidgets.conditionalLine(() -> !isActive && !finished && canPreviewCost(),
                () -> Component.literal(getComputeText())));
        return widgets;
    }

    /** One session line: check mark + target coords + distance/bearing from the radar (computed client-side). */
    private Component targetLine(int i) {
        boolean placed = (sessionPlacedMask & (1 << i)) != 0;
        String mark = placed ? "§a✔" : "§c✘";
        if (i >= sessionTargets.length) {
            return Component.literal(String.format("%s §7#%d", mark, i + 1));
        }
        int tx = RadarSession.unpackX(sessionTargets[i]);
        int tz = RadarSession.unpackZ(sessionTargets[i]);
        double dist = Math.hypot((double) tx - getBlockPos().getX(), (double) tz - getBlockPos().getZ());
        String brg = bearing(tx - getBlockPos().getX(), tz - getBlockPos().getZ());
        return Component.literal(String.format("%s §fX %d, Z %d §7(%.1fk %s)", mark, tx, tz, dist / 1000.0, brg));
    }

    /** 8-point compass bearing from a (dx, dz) offset (+X = East, +Z = South). */
    private static String bearing(double dx, double dz) {
        double ang = (Math.toDegrees(Math.atan2(dz, dx)) + 360.0) % 360.0;
        String[] dirs = { "E", "SE", "S", "SW", "W", "NW", "N", "NE" };
        return dirs[(int) Math.round(ang / 45.0) % 8];
    }

    private void onPrimaryClick() {
        if (isRemote()) {
            return;
        }
        if (isActive) {
            stopScan();
            return;
        }
        if (!hasSession()) {
            initiateSession();
            return;
        }
        logScanGates();
        if (canScan()) {
            WFCore.LOGGER.info("[Radar@{}] gates passed -> startScan()", getBlockPos());
            startScan();
        } else {
            WFCore.LOGGER.info("[Radar@{}] NOT scanning (isActive={}, canScan={})", getBlockPos(), isActive, canScan());
        }
    }

    private void onSecondaryClick() {
        if (isRemote()) {
            return;
        }
        if (hasSession() && !isActive) {
            cancelSession();
        }
    }

    private String getPrimaryButtonText() {
        String key = isActive ? "wfcore.gui.radar.stop_scan"
                : !hasSession() ? "wfcore.gui.radar.initiate_session"
                        : "wfcore.gui.radar.start_scan";
        return Component.translatable(key).getString();
    }

    private String getSecondaryButtonText() {
        return hasSession() && !isActive
                ? Component.translatable("wfcore.gui.radar.cancel_session").getString()
                : "";
    }

    private void logScanGates() {
        WFCore.LOGGER.info("[Radar@{}] gates: formed={} !active={} tier={}(min {})->{} dataStick={} y>=100={}({}) "
                        + "skylight={} energyOK={} computationOK={}",
                getBlockPos(), isFormed(), !isActive, voltageTier, profile.minTier(), voltageTier >= profile.minTier(),
                hasDataStick(),
                isCorrectY(), getBlockPos().getY(), hasSkylightAccess(), drainEnergy(true), hasComputation());
        WFCore.LOGGER.info("[Radar@{}]   detail: energyContainer={} computationProvider={} requiredCWUt={} availCWUt={}",
                getBlockPos(), energyContainer == null ? "null" : "present",
                computationProvider == null ? "null" : computationProvider.getClass().getSimpleName(),
                getRequiredCWUt(), requestCWU(true));
    }

    private String getStatusText() {
        if (!isFormed()) {
            return "§cIncomplete structure";
        }
        if (profile.needsSky && !isCorrectY()) {
            return "§cMust be built at Y >= 100";
        }
        if (profile.needsSky && !hasSkylightAccess()) {
            return "§cNeeds sky access";
        }
        if (voltageTier < profile.minTier()) {
            return "§cRequires an " + GTValues.VN[profile.minTier()] + "+ energy hatch";
        }
        if (hasMaintenanceProblems()) {
            return "§cNeeds maintenance";
        }
        if (isActive) {
            return animAdvancing ? "§eScanning..." : "§6Stalled - no power/computation";
        }
        if (finished) {
            return "§bScan saved to data stick";
        }
        if (!hasDataStick()) {
            return "§eInsert a data stick";
        }
        if (sessionError == 1) {
            return "§cCan't fit calibrators (world border)";
        }
        if (!hasSession()) {
            return "§eInitiate a scan session";
        }
        if (!allCalibratorsPlaced()) {
            return "§ePlace the satellite calibrators";
        }
        if (!computationReady) {
            return String.format("§cNo computation (needs %d CWU/t)", getRequiredCWUt());
        }
        return "§aReady to scan";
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
                canScan(), drainEnergy(true), requestCWU(true), getRequiredCWUt(), hasDataStick(), getStatusText(),
                Integer.bitCount(sessionPlacedMask & fullMask(sessionTargetCount)), sessionTargetCount, targets,
                stickScan, scan);
    }

    private String getProgressText() {
        if (!isActive) {
            return "";
        }
        return String.format("§e%.1f%%", getProgressPercent());
    }

    // ---------------------------------------------------------------------------------------------
    // Merged in from the former RadarBlockEntity. GT 8.0.0 folded MetaMachineBlockEntity into
    // MetaMachine, so the machine *is* the BlockEntity and these overrides belong here.
    // ---------------------------------------------------------------------------------------------

    @Override
    public AABB getRenderBounds() {
        // The dish spans the full ~47-block structure above the controller; inflate generously so the
        // model is never frustum-culled when only its top is on screen.
        return new AABB(getBlockPos()).inflate(64);
    }

    @Override
    public void onUnload() {
        // Drop the render mask when the controller is broken or its chunk unloads. The visual releases it
        // too; this is the path for a client with Flywheel disabled, where no visual was ever built.
        if (level != null && level.isClientSide) {
            RenderMaskManager.removeDisableModel(getBlockPos());
        }
        super.onUnload();
    }

}
