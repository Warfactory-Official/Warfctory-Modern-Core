package com.norwood.wfcore.common.machine;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.utils.ExtendedUseOnContext;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.common.machine.multiblock.part.MaintenanceHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.owner.MachineOwner;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.misc.EnergyContainerList;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.utils.GTUtil;

import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import brachy.modularui.factory.BlockEntityUIFactory;
import com.norwood.wfcore.bombcore.BombLedger;
import com.norwood.wfcore.common.data.WFMissiles;
import com.norwood.wfcore.integration.combinedassault.rail.RailStations;
import com.norwood.wfcore.integration.combinedassault.rail.SiloBerths;
import com.wf.wflib.missile.api.InterceptBattery;
import com.wf.wflib.missile.api.InterceptTarget;
import com.wf.wflib.missile.api.MissileEntity;
import com.wf.wflib.missile.api.MissileData;
import com.wf.wflib.missile.api.WFTelemetry;
import com.wf.wflib.missile.api.WFTelemetryEvent;
import com.wf.wflib.missile.api.WFLibAPI;
import com.wf.wflib.compat.api.WarforgeCompat;
import com.wf.wflib.recon.api.ReconNet;
import com.wf.wflib.recon.api.ReconOwners;
import com.wf.wflib.missile.api.AttackProfile;
import com.wf.wflib.missile.api.MissileItem;
import com.wf.wflib.missile.api.MissilePreset;
import com.wf.wflib.missile.api.MissileBuilder;
import com.wf.wflib.missile.api.IMissileListener;
import com.wf.wflib.missile.api.MissileListenerData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.phys.AABB;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import com.norwood.wfcore.common.gui.MissileLauncherGui;

/**
 * Missile launch silo controller. It launches the one missile on its pad: lowered in by the crane off a missile transporter
 * ({@link #tickLoading}) or, if no train carries it, put in by a player ({@link #loadByHand}). The operator dials in target
 * coordinates (typed, or picked off the chunk map when WarForge is present), and Launch consumes it for an EU cost.
 * An interceptor needs no coordinates: ready on the pad it goes at hostile missiles by itself ({@link Guard}).
 * The GUI is a ModularUI 3 screen built by this machine's own {@code buildUI}, opened from {@link #onUse}
 * like the research unit's.
 */
public class MissileLauncherMachine extends MultiblockControllerMachine
                                    implements IMuiMachine, IMissileListener, IWideRenderBoundsMachine {

    /** Lowest energy-hatch tier the silo will fire at. */
    public static final int MIN_TIER = GTValues.EV;
    // EU drained per launch (a burst, not per-tick). Must fit inside a single energy hatch's buffer or it
    // can never accumulate: a 1A EV hatch holds V[EV]*64 = 131,072 EU, so keep this well under that. At
    // 100k it's a meaningful cost that a lone 1A EV+ hatch can bank between the 5s launch cooldowns.
    public static final long EU_PER_LAUNCH = 60_000L;
    /** Ticks between launches (silo doors + reload). */
    public static final int LAUNCH_COOLDOWN = 100;
    /**
     * Ticks the display missile takes to streak up from the pad to the spawn height on launch. Once it
     * reaches the top the real missile entity is spawned and the pad model hides for the rest of the cooldown.
     */
    public static final int ANIM_TICKS = 14;
    /** targetY value meaning "resolve to the world surface at launch time". */
    public static final int Y_AUTO = -10000;
    /** Blocks above the base launch pad (the 3x3 steel frame) the missile spawns / the display rises to. */
    public static final int MUZZLE_HEIGHT = 20;
    /** Blocks above the pad the display missile's base sits at rest (on top of the frame block). */
    public static final float BASE_LIFT = 1.0f;
    /** Rise speed of the display missile during launch, blocks/tick (drives the exhaust trail's direction). */
    public static final double RISE_SPEED = (MUZZLE_HEIGHT - BASE_LIFT) / (double) ANIM_TICKS;
    public static final int DEFAULT_APPROACH_JOIN_CAP = 1500;
    public static final int MIN_APPROACH_JOIN_CAP = 64;
    public static final int MAX_APPROACH_JOIN_CAP = 4000;


    // The operator's missile pick (item registry id); synced so the GUI highlight + pad model follow it.
    @SaveField
    @SyncToClient
    protected String selectedMissileId = "";
    // Snapshot of the missiles to choose from ({Id, Count} list): the one on the pad, all for a creative operator;
    // rebuilt server-side every AVAILABILITY_INTERVAL ticks and synced whole; both the GUI's pick-list and
    // the BER's pad model read it client-side (a panel-scoped sync could not reach the BER).
    @SaveField
    @SyncToClient
    protected CompoundTag availability = new CompoundTag();
    @SaveField
    @SyncToClient
    protected int targetX;
    @SaveField
    @SyncToClient
    protected int targetY = Y_AUTO;
    @SaveField
    @SyncToClient
    protected int targetZ;
    @SaveField
    @SyncToClient
    protected int cooldown;
    // The missile currently being launched (registry id of the consumed item), kept for the launch
    // animation window + the delayed entity spawn. Synced so the client BER can render it streaking up the
    // silo after the slot has already been emptied. Empty string = no launch in progress.
    @SaveField
    @SyncToClient
    protected String launchedMissileId = "";
    // Server-only: the real missile entity hasn't been spawned yet (the display is still animating up).
    @SaveField
    protected boolean pendingSpawn;
    @SaveField
    protected int pendingTargetX;
    @SaveField
    protected int pendingTargetY = Y_AUTO;
    @SaveField
    protected int pendingTargetZ;
    @SaveField
    protected String pendingAttackProfile = "AUTO";
    @SaveField
    protected String pendingAttackDirection = AttackDirection.AUTO.name();
    @SaveField
    protected int pendingApproachJoinCap = DEFAULT_APPROACH_JOIN_CAP;
    // True once the operator has picked a target (typed a coord or clicked the map). Lets the map open
    // centred on the target instead of the silo. Synced so the GUI sees it the moment it opens.
    @SaveField
    @SyncToClient
    protected boolean hasTarget;
    // The launch gate (tier/energy/missile/cooldown) depends on transient, server-only fields
    // (voltageTier, energyContainer) and the real inventory, so it can only be evaluated server-side.
    // Recompute it each server tick and sync the ordinal so the GUI (which renders on the client) can
    // colour the button and pick the status line without those fields.
    @SyncToClient
    protected int displayState = LaunchState.UNFORMED.ordinal();
    @SaveField
    @SyncToClient
    protected String attackProfile = "AUTO";
    @SaveField
    @SyncToClient
    protected String attackDirection = AttackDirection.AUTO.name();
    @SaveField
    @SyncToClient
    protected int approachJoinCap = DEFAULT_APPROACH_JOIN_CAP;
    @SaveField
    @SyncToClient
    protected CompoundTag telemetry = new CompoundTag();
    @SyncToClient
    protected boolean creativeOverride;
    @Nullable
    protected UUID creativeOperatorId;

    // Stable per-silo identity stamped onto every missile it fires (its "control id"), so its own missiles
    // never intercept each other while still engaging other launchers'. Lazy-init; @SaveField persists it,
    // as 8.0.0's sync system registers a UUID transformer (LDLib had none, hence the old hand-rolled NBT).
    @Nullable
    @SaveField
    protected UUID controlId;
    @SaveField
    protected final List<UUID> trackedMissileIds = new ArrayList<>();
    /** Per-missile miss counter, rebuilt as flights are tracked; deliberately not persisted. */
    protected final Map<UUID, Integer> trackedMissileMisses = new LinkedHashMap<>();
    @Nullable
    @SaveField
    protected UUID trackedMissileId;

    @Nullable
    protected EnergyContainerList energyContainer;
    /** The structure's maintenance hatch part, gathered on form; launching is blocked while it has problems. */
    @Nullable
    protected MaintenanceHatchPartMachine maintenance;
    @Nullable
    protected TickableSubscription tickSub;
    protected int voltageTier = -1;

    /** Ticks between availability snapshot rebuilds. */
    private static final int AVAILABILITY_INTERVAL = 10;
    private int availabilityTimer;
    // Client-side lazily parsed view of the availability snapshot (identity-cached on the tag).
    private final Map<String, Integer> clientAvailable = new LinkedHashMap<>();
    @Nullable
    private CompoundTag parsedFrom;

    /** The missile in the crane or on the pad. One at most, nothing outside reaches it. */
    @SaveField
    protected final NotifiableItemStackHandler silo;

    /** Ticks the pad stays empty before the crane looks for the next missile; ticks between two looks. */
    private static final int REST = 40, LOOK = 20;
    /** Most ticks between two syncs of {@link #loading}. */
    public static final int LOADING_STEP = 10;
    private static final String ID = "id", TICK = "tick", BACK = "back", WAIT = "wait", X = "x", Y = "y", Z = "z", HEADING = "heading";

    /** For clients: what the crane does, and the missile on the pad. */
    @SyncToClient
    private CompoundTag loading = new CompoundTag();
    /** Time of {@link SiloLift}, -1 = the crane is at rest. */
    private int lifting = -1;
    private boolean liftBack;
    private int rested;
    private String waiting = "";
    private SiloBerths.@Nullable Load load;

    /** Blocks round the mouth an interceptor on the pad guards: a Patriot's. */
    public static final int GUARDED = 384;
    private static final InterceptBattery.Settings GUARD = new InterceptBattery.Settings(GUARDED, true, 2, 1, 0, LAUNCH_COOLDOWN);

    /** What the interceptor being launched goes at; null = the nearest hostile. */
    @Nullable
    @SaveField
    protected UUID pendingLock;
    /** While an interceptor is ready on the pad. */
    @Nullable
    private InterceptBattery battery;

    public MissileLauncherMachine(BlockEntityCreationInfo info) {
        super(info);
        this.silo = attachTrait(new NotifiableItemStackHandler(1, IO.NONE, IO.NONE));
    }

    public static boolean isLaunchableMissile(ItemStack stack) {
        return stack.getItem() instanceof MissileItem;
    }

    public static boolean isInterceptor(ItemStack stack) {
        return stack.getItem() instanceof MissileItem missile && missile.preset().isInterceptor();
    }

    //////////////////// structure lifecycle ////////////////////

    @Override
    public void onLoad() {
        super.onLoad();
        if (!isRemote() && tickSub == null) {
            tickSub = subscribeServerTick(this::tickLauncher);
        }
        if (!isRemote() && isFormed()) {
            refreshStructureCapabilities();
            registerMissileListener();
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (tickSub != null) {
            tickSub.unsubscribe();
            tickSub = null;
        }
        creativeOverride = false;
        creativeOperatorId = null;
        standDown();
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        refreshStructureCapabilities();
        if (!isRemote()) {
            setDisplayState(computeLaunchState());
            registerMissileListener();
        }
    }

    private void refreshStructureCapabilities() {
        List<IEnergyContainer> containers = new ArrayList<>();
        this.maintenance = null;
        for (MultiblockPartMachine part : getParts()) {
            if (part instanceof MaintenanceHatchPartMachine maintenanceMachine) {
                this.maintenance = maintenanceMachine;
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
        if (containers.isEmpty()) {
            this.energyContainer = null;
            this.voltageTier = -1;
        } else {
            this.energyContainer = new EnergyContainerList(containers);
            this.voltageTier = GTUtil.getTierByVoltage(energyContainer.getInputVoltage());
        }
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        this.energyContainer = null;
        this.maintenance = null;
        this.voltageTier = -1;
        setDisplayState(LaunchState.UNFORMED);
        if (!isRemote()) {
            // What the crane held stands on the pad.
            restCrane();
            tellLoading();
            standDown();
            deregisterMissileListener();
        }
    }

    protected void tickLauncher() {
        // A creative test launch may continue after its operator closes the override through a normal click.
        if (!isFormed() && !creativeOverride && cooldown <= 0 && trackedMissileIds.isEmpty()) {
            setDisplayState(LaunchState.UNFORMED);
            return;
        }
        if (isFormed() && energyContainer == null) refreshStructureCapabilities();
        tickLoading();
        if (cooldown > 0) {
            setCooldown(cooldown - 1);
            if (maintenance != null) {
                maintenance.calculateMaintenance(); // the launch/reload cycle counts as active time
            }
            // Once the display missile has streaked up to the spawn height (ANIM_TICKS after the click),
            // release the real missile entity from the top of the silo.
            if (pendingSpawn && cooldown <= LAUNCH_COOLDOWN - ANIM_TICKS) {
                spawnLaunchedMissile();
                pendingSpawn = false;
            }
            // Cooldown finished: clear the launch so the pad shows the (next) selected missile again.
            if (cooldown == 0 && !launchedMissileId.isEmpty()) {
                setLaunchedMissileId("");
            }
        }
        tickGuard();
        if (++availabilityTimer >= AVAILABILITY_INTERVAL) {
            availabilityTimer = 0;
            rebuildAvailability();
            refreshTelemetry();
        }
        setDisplayState(computeLaunchState());
    }

    //////////////////// interceptors ////////////////////

    /** Every server tick. */
    private void tickGuard() {
        if (!isInterceptor(getSiloMissile()) || computeLaunchState(false) != LaunchState.READY || !(getLevel() instanceof ServerLevel level)) {
            standDown();
            return;
        }
        if (battery == null) {
            // By position the silo listens itself.
            battery = new InterceptBattery(new Guard(), getBlockPos().asLong(), controlId());
        }
        battery.tick(level, GUARD);
    }

    private void standDown() {
        if (battery != null && getLevel() instanceof ServerLevel level) {
            battery.release(level);
        }
        battery = null;
    }

    private final class Guard implements InterceptBattery.Mount {

        @Override
        public Vec3 muzzle() {
            return muzzlePos();
        }

        @Override
        public UUID controlId() {
            return MissileLauncherMachine.this.controlId();
        }

        @Override
        public @Nullable UUID team() {
            return WarforgeCompat.factionClaiming(getLevel(), getBlockPos());
        }

        @Override
        public long netId() {
            return ReconNet.netId(ReconOwners.owningAt((ServerLevel) getLevel(), getBlockPos()));
        }

        @Override
        public double interceptorSpeed() {
            return getSiloMissile().getItem() instanceof MissileItem missile ? missile.preset().cruiseSpeed() : Double.NaN;
        }

        /** Straight up the shaft. */
        @Override
        public boolean lay(Vec3 aimPoint) {
            return true;
        }

        @Override
        public boolean fire(InterceptTarget target) {
            ItemStack taken = extractSelected(false);
            if (!isInterceptor(taken)) {
                return false;
            }
            drainEnergy(false);
            launch(taken, target.interceptEntity().getUUID());
            return true;
        }

        @Override
        public boolean valid() {
            return listenerValid();
        }
    }

    /** The selected missile is an interceptor. Both sides. */
    public boolean intercepts() {
        return !selectedMissileId.isEmpty() && isInterceptor(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(selectedMissileId))));
    }

    //////////////////// range ////////////////////

    @Nullable
    private MissilePreset selectedPreset() {
        return !selectedMissileId.isEmpty() && BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(selectedMissileId)) instanceof MissileItem missile ?
                missile.preset() : null;
    }

    /** Blocks the selected missile flies under power, straight at its target; an interceptor: {@link #GUARDED}. NaN = none selected. Both sides. */
    public double missileRange() {
        MissilePreset preset = selectedPreset();
        return preset == null ? Double.NaN : preset.isInterceptor() ? GUARDED : MissileRange.of(preset, muzzlePos());
    }

    /** Blocks the selected missile lacks to its target, along the chosen approach; 0 = gets there. Both sides. */
    public double missingRange() {
        MissilePreset preset = selectedPreset();
        if (preset == null || preset.isInterceptor() || !hasTarget) {
            return 0;
        }
        AttackDirection from = AttackDirection.byName(attackDirection);
        Vec3 muzzle = muzzlePos();
        return MissileRange.missing(preset, muzzle, new Vec3(targetX + 0.5, targetY == Y_AUTO ? muzzle.y : targetY, targetZ + 0.5),
                from == AttackDirection.AUTO ? null : from.vector(), approachJoinCap);
    }

    public boolean outOfRange() {
        return missingRange() > 0;
    }

    //////////////////// targeting ////////////////////

    public int getTargetX() {
        return targetX;
    }

    public void setTargetX(int x) {
        updateTargetX(x);
        markHasTarget();
    }

    public int getTargetY() {
        return targetY;
    }

    public void setTargetY(int y) {
        if (targetY != y) {
            targetY = y;
            syncDataHolder.markClientSyncFieldDirty("targetY");
        }
    }

    public int getTargetZ() {
        return targetZ;
    }

    public void setTargetZ(int z) {
        updateTargetZ(z);
        markHasTarget();
    }

    private void updateTargetX(int x) {
        if (targetX != x) {
            targetX = x;
            syncDataHolder.markClientSyncFieldDirty("targetX");
        }
    }

    private void updateTargetZ(int z) {
        if (targetZ != z) {
            targetZ = z;
            syncDataHolder.markClientSyncFieldDirty("targetZ");
        }
    }

    private void markHasTarget() {
        if (!hasTarget) {
            hasTarget = true;
            syncDataHolder.markClientSyncFieldDirty("hasTarget");
        }
    }

    /** Whether a target has been dialed in (drives whether the map opens centred on it or on the silo). */
    public boolean hasTarget() {
        return hasTarget;
    }

    public String getAttackProfileName() {
        return attackProfile;
    }

    public void setAttackProfileName(String name) {
        if (name == null) return;
        if (name.equals("AUTO")) {
            updateAttackProfile("AUTO");
            return;
        }
        try {
            updateAttackProfile(AttackProfile.valueOf(name).name());
        } catch (IllegalArgumentException ignored) {
            // Reject malformed client values instead of silently changing the launch profile.
        }
    }

    private void updateAttackProfile(String name) {
        if (!attackProfile.equals(name)) {
            attackProfile = name;
            syncDataHolder.markClientSyncFieldDirty("attackProfile");
        }
    }

    public String getAttackDirectionName() {
        return attackDirection;
    }

    public void setAttackDirectionName(String name) {
        if (name == null) return;
        try {
            String direction = AttackDirection.valueOf(name).name();
            if (!attackDirection.equals(direction)) {
                attackDirection = direction;
                syncDataHolder.markClientSyncFieldDirty("attackDirection");
            }
        } catch (IllegalArgumentException ignored) {
            // Reject malformed client values.
        }
    }

    public int getApproachJoinCap() {
        return approachJoinCap;
    }

    public void setApproachJoinCap(int blocks) {
        int cap = Math.max(MIN_APPROACH_JOIN_CAP, Math.min(MAX_APPROACH_JOIN_CAP, blocks));
        if (approachJoinCap != cap) {
            approachJoinCap = cap;
            syncDataHolder.markClientSyncFieldDirty("approachJoinCap");
        }
    }

    public CompoundTag getTelemetrySnapshot() {
        return telemetry;
    }

    public boolean hasActiveTrackedMissile() {
        return telemetry.getBoolean("Active");
    }

    public int getTrackedMissileX() {
        return (int) Math.floor(telemetry.getDouble("X"));
    }

    public int getTrackedMissileZ() {
        return (int) Math.floor(telemetry.getDouble("Z"));
    }

    /** Map-pick entry point: sets X/Z and resets Y to auto (the client has no height data for far chunks). */
    public void setTargetXZFromMap(int blockX, int blockZ) {
        updateTargetX(blockX);
        updateTargetZ(blockZ);
        setTargetY(Y_AUTO);
        markHasTarget();
    }

    //////////////////// loading off a missile transporter ////////////////////

    /** The missile on the pad or in the crane, or EMPTY. Server. */
    public ItemStack getSiloMissile() {
        return silo.getStackInSlot(0);
    }

    /** Every server tick while formed. */
    private void tickLoading() {
        if (!isFormed() || !RailStations.isLoaded() || !(getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (lifting < 0) {
            boolean free = getSiloMissile().isEmpty() && cooldown <= 0;
            rested = free ? rested + 1 : 0;
            if (!free) {
                waiting = "";
            } else if (rested >= REST && rested % LOOK == 0) {
                SiloBerths.Found found = SiloBerths.find(level, this);
                waiting = found.why() == null ? "" : found.why();
                load = found.load();
                liftBack = false;
                lifting = load == null ? -1 : 0;
            }
        } else {
            if (lifting < SiloLift.TAKE && !liftBack) {
                liftBack = !SiloBerths.stays(level, load);
            }
            lifting += liftBack ? -1 : 1;
            if (lifting == SiloLift.TAKE && !liftBack) {
                silo.storage.setStackInSlot(0, SiloBerths.take(level, load));
                siloChanged();
            }
            if (lifting < 0 || lifting > SiloLift.END) {
                restCrane();
            }
        }
        tellLoading();
    }

    /** Puts one of {@code held} on the free pad. Server. */
    boolean loadByHand(ItemStack held) {
        if (!isFormed() || lifting >= 0 || cooldown > 0 || !getSiloMissile().isEmpty() || !isLaunchableMissile(held) ||
                !MissileFactoryMachine.byHand(held)) {
            return false;
        }
        silo.storage.setStackInSlot(0, held.copyWithCount(1));
        siloChanged();
        return true;
    }

    private void restCrane() {
        lifting = -1;
        liftBack = false;
        rested = 0;
        load = null;
        waiting = "";
    }

    private void siloChanged() {
        reportSmallNukes();
        rebuildAvailability();
    }

    private void tellLoading() {
        CompoundTag tag = new CompoundTag();
        ItemStack round = getSiloMissile().isEmpty() && load != null ? load.round() : getSiloMissile();
        if (!round.isEmpty()) {
            tag.putString(ID, BuiltInRegistries.ITEM.getKey(round.getItem()).toString());
        }
        if (!waiting.isEmpty()) {
            tag.putString(WAIT, waiting);
        }
        if (lifting >= 0 && load != null) {
            Vec3 from = load.at().subtract(Vec3.atBottomCenterOf(launchPadPos()));
            tag.putDouble(X, from.x);
            tag.putDouble(Y, from.y);
            tag.putDouble(Z, from.z);
            tag.putFloat(HEADING, load.heading());
            tag.putBoolean(BACK, liftBack);
            // At once where it turns round or the missile changes hands.
            boolean now = lifting % LOADING_STEP == 0 || lifting == SiloLift.TAKE || !loading.contains(TICK) || loading.getBoolean(BACK) != liftBack;
            tag.putInt(TICK, now ? lifting : loading.getInt(TICK));
        }
        if (!tag.equals(loading)) {
            loading = tag;
            syncDataHolder.markClientSyncFieldDirty("loading");
        }
    }

    /** The missile on the pad or the one the crane is after, or EMPTY. Both sides. */
    public ItemStack getLoadingStack() {
        ResourceLocation id = ResourceLocation.tryParse(loading.getString(ID));
        return !loading.getString(ID).isEmpty() && BuiltInRegistries.ITEM.get(id) instanceof MissileItem item ? new ItemStack(item) : ItemStack.EMPTY;
    }

    /** Time of {@link SiloLift} when this was sent, -1 = the crane is at rest. Both sides. */
    public int loadingTick() {
        return loading.contains(TICK) ? loading.getInt(TICK) : -1;
    }

    /** The transporter left: the crane goes back without it. */
    public boolean loadingBack() {
        return loading.getBoolean(BACK);
    }

    /** Middle of the missile on its transporter, as in {@link SiloLift}. */
    public Vec3 loadingFrom() {
        return new Vec3(loading.getDouble(X), loading.getDouble(Y), loading.getDouble(Z));
    }

    public float loadingHeading() {
        return loading.getFloat(HEADING);
    }

    /** Key of what the crane waits for; empty = nothing. Both sides. */
    public String loadingWait() {
        return loading.getString(WAIT);
    }

    /** Changes with every message. */
    public Object loadingMessage() {
        return loading;
    }

    /** Direction of the boom at rest, as in {@link SiloLift}: away from the controller. */
    public float craneHome() {
        Direction back = getFrontFacing().getOpposite();
        return SiloLift.angle(back.getStepX(), back.getStepZ());
    }

    /** One on the pad counts as held, like one in a factory. */
    private void reportSmallNukes() {
        if (getLevel() instanceof ServerLevel level) {
            BombLedger.get(level).stock(GlobalPos.of(level.dimension(), getBlockPos()), MissileFactoryMachine.nukeHolder(this),
                    WFMissiles.MININUKE.isIn(getSiloMissile()) ? 1 : 0);
        }
    }

    @Override
    public void onMachineDestroyed() {
        super.onMachineDestroyed();
        if (getLevel() instanceof ServerLevel level) {
            BombLedger.get(level).stock(GlobalPos.of(level.dimension(), getBlockPos()), MissileFactoryMachine.nukeHolder(this), 0);
        }
    }

    //////////////////// availability ////////////////////

    /** Server: rebuild the synced snapshot; also auto-selects when the current pick vanished. */
    protected void rebuildAvailability() {
        if (isRemote()) {
            return;
        }
        Map<String, Integer> merged = new LinkedHashMap<>();
        if (creativeOverride) {
            for (var item : BuiltInRegistries.ITEM) {
                ItemStack stack = new ItemStack(item);
                if (isLaunchableMissile(stack)) {
                    merged.put(BuiltInRegistries.ITEM.getKey(item).toString(), 1);
                }
            }
        } else if (!getSiloMissile().isEmpty()) {
            merged.put(BuiltInRegistries.ITEM.getKey(getSiloMissile().getItem()).toString(), 1);
        }
        // Auto-heal the selection: pick the first available type when none is selected or the selected
        // type ran out. Leave it empty only when nothing at all is available.
        if ((selectedMissileId.isEmpty() || !merged.containsKey(selectedMissileId)) && !merged.isEmpty()) {
            setSelectedMissileId(merged.keySet().iterator().next());
        }

        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        merged.forEach((id, count) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("Id", id);
            entry.putInt("Count", count);
            list.add(entry);
        });
        tag.put("Missiles", list);
        if (!tag.equals(availability)) {
            setAvailability(tag); // only on change, so @SyncToClient traffic stays quiet
        }
    }

    /** Client-side lazily parsed availability (id -> count, insertion-ordered). */
    private void ensureParsed() {
        if (availability == parsedFrom) {
            return;
        }
        parsedFrom = availability;
        clientAvailable.clear();
        ListTag list = availability.getList("Missiles", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            clientAvailable.put(entry.getString("Id"), entry.getInt("Count"));
        }
    }

    /** Available missiles by registry id (synced snapshot; safe on both sides). */
    public Map<String, Integer> getAvailableMissiles() {
        ensureParsed();
        return clientAvailable;
    }

    public String getSelectedMissileId() {
        return selectedMissileId;
    }

    /** Server-side (from the GUI's selection sync): picks a missile if it's in the current snapshot. */
    public void selectMissile(String missileId) {
        if (missileId != null && getAvailableMissiles().containsKey(missileId)) {
            setSelectedMissileId(missileId);
        }
    }

    private void setSelectedMissileId(String id) {
        if (!selectedMissileId.equals(id)) {
            selectedMissileId = id;
            syncDataHolder.markClientSyncFieldDirty("selectedMissileId");
        }
    }

    /** Takes the selected missile off the pad, or EMPTY. */
    protected ItemStack extractSelected(boolean creativeAccess) {
        if (selectedMissileId.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (creativeAccess) {
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(selectedMissileId));
            ItemStack stack = new ItemStack(item);
            return isLaunchableMissile(stack) ? stack : ItemStack.EMPTY;
        }
        if (!siloHolds(selectedMissileId)) {
            return ItemStack.EMPTY;
        }
        ItemStack taken = silo.storage.extractItem(0, 1, false);
        siloChanged();
        return taken;
    }

    /**
     * The selected missile for the BER's at-rest pad model: shown while it is
     * available. Client-safe (reads only synced state).
     */
    public ItemStack getDisplayStack() {
        if (selectedMissileId.isEmpty() || !getAvailableMissiles().containsKey(selectedMissileId)) {
            return ItemStack.EMPTY;
        }
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(selectedMissileId));
        return item instanceof MissileItem ? new ItemStack(item) : ItemStack.EMPTY;
    }

    /**
     * The world position of the display missile's tail (nozzle) during the launch rise, for the exhaust
     * trail to stream from; {@code null} when the silo isn't mid-launch. Uses the integer cooldown (the
     * flywheel trail bridges per-tick motion itself), so it's stable across frames.
     */
    @Nullable
    public Vec3 trailSourceWorld() {
        if (cooldown == 0 || launchedMissileId.isEmpty()) {
            return null;
        }
        int elapsed = LAUNCH_COOLDOWN - cooldown;
        if (elapsed > ANIM_TICKS) {
            return null; // missile has left the silo
        }
        float frac = Math.min(1f, elapsed / (float) ANIM_TICKS);
        float lift = BASE_LIFT + frac * (MUZZLE_HEIGHT - BASE_LIFT);
        BlockPos pad = launchPadPos();
        return new Vec3(pad.getX() + 0.5, pad.getY() + lift, pad.getZ() + 0.5);
    }

    /** The missile currently launching (for the client BER's rise animation), or EMPTY if none. */
    public ItemStack getLaunchedStack() {
        if (launchedMissileId.isEmpty()) {
            return ItemStack.EMPTY;
        }
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(launchedMissileId));
        return item instanceof MissileItem ? new ItemStack(item) : ItemStack.EMPTY;
    }

    public int getCooldown() {
        return cooldown;
    }

    //////////////////// launching ////////////////////

    /**
     * The authoritative launch gate, evaluated server-side only (it reads {@link #voltageTier},
     * {@link #energyContainer} and the real inventory, none of which exist client-side). The GUI must use
     * {@link #getDisplayState()} instead, which returns the synced result of this.
     */
    public LaunchState computeLaunchState() {
        return computeLaunchState(creativeOverride);
    }

    public LaunchState computeLaunchState(Player player) {
        return computeLaunchState(hasCreativeAccess(player));
    }

    private LaunchState computeLaunchState(boolean creativeAccess) {
        if (lifting >= 0) return LaunchState.LOADING;
        if (creativeAccess) {
            if (selectedMissileId.isEmpty() || !getAvailableMissiles().containsKey(selectedMissileId)) {
                return LaunchState.NO_MISSILE;
            }
            if (!hasTarget && !intercepts()) return LaunchState.NO_TARGET;
            if (cooldown > 0) return LaunchState.COOLDOWN;
            return LaunchState.READY;
        }
        if (!isFormed()) return LaunchState.UNFORMED;
        if (voltageTier < MIN_TIER) return LaunchState.LOW_TIER;
        if (hasMaintenanceProblems()) return LaunchState.MAINTENANCE;
        if (!siloHolds(selectedMissileId)) {
            return LaunchState.NO_MISSILE;
        }
        if (!hasTarget && !intercepts()) return LaunchState.NO_TARGET;
        if (cooldown > 0) return LaunchState.COOLDOWN;
        if (!drainEnergy(true)) return LaunchState.NO_ENERGY;
        return LaunchState.READY;
    }

    private boolean siloHolds(String missileId) {
        return BuiltInRegistries.ITEM.getKey(getSiloMissile().getItem()).toString().equals(missileId);
    }

    /** The synced launch state, safe to read on the client (drives the GUI button colour + status line). */
    public LaunchState getDisplayState() {
        return LaunchState.values()[displayState];
    }

    /** True when a maintenance hatch is present and reporting unfixed problems (launching is blocked until fixed). */
    public boolean hasMaintenanceProblems() {
        return maintenance != null && maintenance.hasMaintenanceProblems();
    }

    /**
     * Server-side (invoked from the GUI's launch button through an interaction sync handler): takes
     * the selected missile off the pad + {@link #EU_PER_LAUNCH} and starts the launch
     * sequence — the display missile streaks up the silo, then {@link #spawnLaunchedMissile()} releases the
     * real entity {@link #ANIM_TICKS} ticks later (see {@link #tickLauncher()}).
     */
    public void requestLaunch(Player player) {
        boolean creativeAccess = hasCreativeAccess(player);
        if (isRemote() || computeLaunchState(creativeAccess) != LaunchState.READY ||
                !(getLevel() instanceof ServerLevel)) {
            return;
        }
        // Extract before draining energy, so a pull that races out from under us costs nothing.
        ItemStack taken = extractSelected(creativeAccess);
        if (!(taken.getItem() instanceof MissileItem)) {
            return;
        }
        if (!creativeAccess) drainEnergy(false);
        launch(taken, null);
    }

    /** {@code lock}: for an interceptor, see {@link #pendingLock}. */
    private void launch(ItemStack taken, @Nullable UUID lock) {
        pendingLock = lock;
        setLaunchedMissileId(BuiltInRegistries.ITEM.getKey(taken.getItem()).toString());
        pendingTargetX = targetX;
        pendingTargetY = targetY;
        pendingTargetZ = targetZ;
        pendingAttackProfile = attackProfile;
        pendingAttackDirection = attackDirection;
        pendingApproachJoinCap = approachJoinCap;
        pendingSpawn = true;
        setCooldown(LAUNCH_COOLDOWN);
        rebuildAvailability();
    }

    /** Releases the real missile entity from the silo mouth once the display missile has risen to it. */
    private void spawnLaunchedMissile() {
        if (!(getLevel() instanceof ServerLevel serverLevel) || launchedMissileId.isEmpty()) {
            return;
        }
        if (!(BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(launchedMissileId))
                instanceof MissileItem missileItem)) {
            return;
        }
        if (missileItem.preset().isInterceptor()) {
            MissileEntity interceptor = missileItem.preset().build(serverLevel, muzzlePos());
            if (pendingLock != null) {
                interceptor.interceptor().setLock(pendingLock);
            }
            release(serverLevel, interceptor);
            return;
        }
        int y = pendingTargetY == Y_AUTO
                ? serverLevel.getHeight(Heightmap.Types.WORLD_SURFACE, pendingTargetX, pendingTargetZ)
                : pendingTargetY;
        MissilePreset preset = missileItem.preset();
        MissileBuilder builder = preset.builder(serverLevel,
                new Vec3(pendingTargetX + 0.5, y, pendingTargetZ + 0.5));
        if (!pendingAttackProfile.equals("AUTO")) {
            builder.attackProfile(AttackProfile.byName(pendingAttackProfile));
        }
        builder.approachJoinCap(Math.max(MIN_APPROACH_JOIN_CAP,
                Math.min(MAX_APPROACH_JOIN_CAP, pendingApproachJoinCap)));
        MissileEntity missile = builder.build();
        AttackDirection direction = AttackDirection.byName(pendingAttackDirection);
        if (direction != AttackDirection.AUTO) {
            missile.flight().setAttackApproachDir(direction.vector());
        }
        release(serverLevel, missile);
    }

    /** Out of the silo's mouth. */
    private void release(ServerLevel serverLevel, MissileEntity missile) {
        missile.setControlId(controlId());
        // Own the missile for the WarForge faction claiming the silo's chunk, so friendly interceptor
        // batteries don't engage it. wflib' own compat no-ops safely without WarForge installed.
        missile.setTeamId(WarforgeCompat.factionClaiming(serverLevel, getBlockPos()));
        Vec3 muzzle = muzzlePos();
        missile.moveTo(muzzle.x, muzzle.y, muzzle.z, 0.0f, 0.0f);
        if (serverLevel.addFreshEntity(missile)) {
            trackedMissileId = missile.getUUID();
            trackedMissileIds.add(trackedMissileId);
            WFLibAPI.openTelemetry(missile);
            refreshTelemetry();
        }
    }

    private void refreshTelemetry() {
        if (!(getLevel() instanceof ServerLevel serverLevel)) return;
        CompoundTag tag = new CompoundTag();
        ListTag activeTags = new ListTag();
        Iterator<UUID> tracked = trackedMissileIds.iterator();
        while (tracked.hasNext()) {
            UUID id = tracked.next();
            MissileData data = WFLibAPI.getMissileData(serverLevel, id);
            if (data == null) {
                WFTelemetry missingTelemetry = WFLibAPI.getTelemetry(id);
                int misses = trackedMissileMisses.merge(id, 1, Integer::sum);
                if (isTerminalTelemetry(missingTelemetry) || misses >= 12) {
                    tracked.remove();
                    trackedMissileMisses.remove(id);
                } else {
                    CompoundTag previous = previousActiveMissile(id);
                    if (previous != null) activeTags.add(previous.copy());
                }
                continue;
            }
            trackedMissileMisses.remove(id);
            CompoundTag activeTag = new CompoundTag();
            activeTag.putUUID("Id", id);
            activeTag.putBoolean("Simulated", data.simulated());
            activeTag.putString("Model", data.model());
            activeTag.putString("Phase", data.phase());
            activeTag.putDouble("X", data.pos().x);
            activeTag.putDouble("Y", data.pos().y);
            activeTag.putDouble("Z", data.pos().z);
            activeTags.add(activeTag);
        }
        tag.put("TrackedMissiles", activeTags);

        if (!trackedMissileIds.isEmpty()) {
            trackedMissileId = trackedMissileIds.get(trackedMissileIds.size() - 1);
        }

        if (trackedMissileId != null) {
            tag.putUUID("Id", trackedMissileId);
            boolean sameTrackedMissile = telemetry.hasUUID("Id") &&
                    trackedMissileId.equals(telemetry.getUUID("Id"));
            MissileData data = WFLibAPI.getMissileData(serverLevel, trackedMissileId);
            if (data != null) {
                tag.putBoolean("Active", true);
                tag.putBoolean("Simulated", data.simulated());
                tag.putString("Model", data.model());
                tag.putString("Phase", data.phase());
                tag.putDouble("X", data.pos().x);
                tag.putDouble("Y", data.pos().y);
                tag.putDouble("Z", data.pos().z);
                tag.putDouble("Speed", data.speed());
                tag.putInt("Fuel", data.fuel());
                tag.putInt("FuelCapacity", data.fuelCapacity());
                tag.putInt("Eta", data.etaTicks());
                tag.putBoolean("CanReach", data.canReach());
            }
            WFTelemetry missileTelemetry = WFLibAPI.getTelemetry(trackedMissileId);
            if (missileTelemetry == null && data != null) {
                if (serverLevel.getEntity(trackedMissileId) instanceof MissileEntity missile) {
                    missileTelemetry = WFLibAPI.openTelemetry(missile);
                } else {
                    missileTelemetry = WFLibAPI.openTelemetry(trackedMissileId, serverLevel.getGameTime());
                }
            }
            if (missileTelemetry != null) {
                List<WFTelemetryEvent> events = missileTelemetry.events();
                ListTag eventTags = sameTrackedMissile
                        ? telemetry.getList("Events", Tag.TAG_COMPOUND).copy()
                        : new ListTag();
                for (WFTelemetryEvent event : events) {
                    boolean present = false;
                    for (int i = 0; i < eventTags.size(); i++) {
                        CompoundTag old = eventTags.getCompound(i);
                        if (old.getLong("Time") == event.gameTime() &&
                                old.getString("Type").equals(event.type().name()) &&
                                old.getDouble("X") == event.x() && old.getDouble("Y") == event.y() &&
                                old.getDouble("Z") == event.z() && old.getBoolean("Simulated") == event.simulated() &&
                                old.getString("Detail").equals(event.detail() == null ? "" : event.detail())) {
                            present = true;
                            break;
                        }
                    }
                    if (!present) {
                        CompoundTag eventTag = new CompoundTag();
                        eventTag.putString("Type", event.type().name());
                        eventTag.putLong("Time", event.gameTime());
                        eventTag.putDouble("X", event.x());
                        eventTag.putDouble("Y", event.y());
                        eventTag.putDouble("Z", event.z());
                        eventTag.putBoolean("Simulated", event.simulated());
                        eventTag.putString("Detail", event.detail() == null ? "" : event.detail());
                        eventTags.add(eventTag);
                        if (eventTags.size() > 8) eventTags.remove(0);
                    }
                }
                tag.put("Events", eventTags);
            } else if (sameTrackedMissile) {
                tag.put("Events", telemetry.getList("Events", Tag.TAG_COMPOUND).copy());
            }
        }
        if (!tag.equals(telemetry)) setTelemetry(tag);
    }

    @Nullable
    private CompoundTag previousActiveMissile(UUID id) {
        ListTag previous = telemetry.getList("TrackedMissiles", Tag.TAG_COMPOUND);
        for (int i = 0; i < previous.size(); i++) {
            CompoundTag entry = previous.getCompound(i);
            if (entry.hasUUID("Id") && id.equals(entry.getUUID("Id"))) return entry;
        }
        return null;
    }

    private static boolean isTerminalTelemetry(@Nullable WFTelemetry missileTelemetry) {
        if (missileTelemetry == null || missileTelemetry.latest() == null) return false;
        return switch (missileTelemetry.latest().type()) {
            case INTERCEPTED, DESTROYED, IMPACTED, DETONATED -> true;
            default -> false;
        };
    }

    /**
     * The launch point: {@link #MUZZLE_HEIGHT} above the launch pad, so the missile rises from the base.
     */
    private Vec3 muzzlePos() {
        return Vec3.atCenterOf(launchPadPos()).add(0.0, MUZZLE_HEIGHT, 0.0);
    }

    /**
     * The 3x3 galvanised-steel frame at the base centre (the silo's launch pad) — the geometric centre of
     * the bottom layer. Its offset from the controller is resolved through the pattern's relative directions
     * (same technique as the radar's hidden-block mapping), so it stays correct for any facing. Falls back to
     * the controller position if the controller symbol can't be located in the pattern. Also used by the
     * client BER to stand the missile model on the pad.
     */
    public BlockPos launchPadPos() {
        String[][] aisles = MissileLauncherStructure.AISLES;
        int cChar = -1, cString = -1, cAisle = -1;
        outer:
        for (int a = 0; a < aisles.length; a++) {
            for (int s = 0; s < aisles[a].length; s++) {
                int idx = aisles[a][s].indexOf('S');
                if (idx >= 0) {
                    cAisle = a;
                    cString = s;
                    cChar = idx;
                    break outer;
                }
            }
        }
        if (cChar < 0) {
            return getBlockPos(); // controller not found; safe fallback
        }
        int padChar = aisles[0][0].length() / 2; // 9 wide -> centre char 4
        int padAisle = aisles.length / 2;         // 9 aisles -> centre aisle 4

        Direction front = getFrontFacing();
        Direction up = getUpwardsFacing();
        boolean flipped = isFlipped();
        Direction charDir = RelativeDirection.FRONT.getRelativeFacing(front, up, flipped);
        Direction stringDir = RelativeDirection.UP.getRelativeFacing(front, up, flipped);
        Direction aisleDir = RelativeDirection.RIGHT.getRelativeFacing(front, up, flipped);

        return getBlockPos()
                .relative(charDir, padChar - cChar)
                .relative(stringDir, -cString) // pad is on the bottom layer (string 0)
                .relative(aisleDir, padAisle - cAisle);
    }

    protected boolean drainEnergy(boolean simulate) {
        if (energyContainer == null) {
            return false;
        }
        long result = energyContainer.getEnergyStored() - EU_PER_LAUNCH;
        if (result >= 0L && result <= energyContainer.getEnergyCapacity()) {
            if (!simulate) {
                energyContainer.removeEnergy(EU_PER_LAUNCH);
            }
            return true;
        }
        return false;
    }

    protected UUID controlId() {
        if (controlId == null) {
            controlId = UUID.randomUUID();
        }
        return controlId;
    }

    //////////////////// interaction (open the brachy launch GUI) ////////////////////

    @Override
    public InteractionResult onUseWithItem(ExtendedUseOnContext context) {
        Player player = context.getPlayer();
        ItemStack held = context.getItemInHand();
        if (player == null || !isLaunchableMissile(held) || !MissileFactoryMachine.byHand(held) || !MachineOwner.canOpenOwnerMachine(player, this)) {
            return super.onUseWithItem(context);
        }
        if (!isRemote()) {
            if (loadByHand(held)) {
                held.consume(1, player);
            } else {
                player.displayClientMessage(Component.translatable("wfcore.machine.missile_launcher.not_free"), true);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult onUse(ExtendedUseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        if (player.isShiftKeyDown() && player.isCreative()) {
            if (!isRemote()) {
                beginCreativeAccess(player);
                BlockEntityUIFactory.INSTANCE.open(player, getBlockPos());
            }
            return InteractionResult.SUCCESS;
        }
        // Shift-click is reserved for the multiblock structure preview (empty hand + unformed), so hand it
        // back to the MultiblockControllerMachine default instead of swallowing it — that default is what
        // renders the in-world hologram. Returning PASS here (as before) short-circuited it.
        if (player.isShiftKeyDown()) return super.onUse(context);
        if (!isRemote()) {
            endCreativeAccess(player);
            // open(player, BlockPos) — NOT open(player, blockEntity): the latter verifies against the
            // client player (MCHelper.getPlayer()) and throws a dimension mismatch when called server-side.
            BlockEntityUIFactory.INSTANCE.open(player, getBlockPos());
        }
        return InteractionResult.SUCCESS;
    }

    private void beginCreativeAccess(Player player) {
        creativeOperatorId = player.getUUID();
        creativeOverride = true;
        rebuildAvailability();
        setDisplayState(computeLaunchState());
    }

    public void endCreativeAccess(Player player) {
        if (isRemote() || creativeOperatorId == null || !creativeOperatorId.equals(player.getUUID())) return;
        creativeOperatorId = null;
        creativeOverride = false;
        rebuildAvailability();
        setDisplayState(computeLaunchState());
    }

    private boolean hasCreativeAccess(Player player) {
        if (player == null || !creativeOverride || creativeOperatorId == null ||
                !creativeOperatorId.equals(player.getUUID())) {
            return false;
        }
        if (!player.isCreative()) {
            endCreativeAccess(player);
            return false;
        }
        return true;
    }

    public enum LaunchState {
        UNFORMED,
        LOW_TIER,
        NO_MISSILE,
        NO_ENERGY,
        COOLDOWN,
        READY,
        MAINTENANCE,
        NO_TARGET,
        /** The crane is over the mouth. */
        LOADING
    }

    public enum AttackDirection {
        AUTO(0, 0),
        N(0, -1),
        NE(1, -1),
        E(1, 0),
        SE(1, 1),
        S(0, 1),
        SW(-1, 1),
        W(-1, 0),
        NW(-1, -1);

        private final int x;
        private final int z;

        AttackDirection(int x, int z) {
            this.x = x;
            this.z = z;
        }

        public Vec3 vector() {
            return new Vec3(x, 0.0, z).normalize();
        }

        public static AttackDirection byName(String name) {
            try {
                return valueOf(name);
            } catch (IllegalArgumentException | NullPointerException ignored) {
                return AUTO;
            }
        }
    }

    private void setCooldown(int ticks) {
        if (cooldown != ticks) {
            cooldown = ticks;
            syncDataHolder.markClientSyncFieldDirty("cooldown");
        }
    }

    private void setLaunchedMissileId(String id) {
        if (!launchedMissileId.equals(id)) {
            launchedMissileId = id;
            syncDataHolder.markClientSyncFieldDirty("launchedMissileId");
        }
    }

    private void setDisplayState(LaunchState state) {
        if (displayState != state.ordinal()) {
            displayState = state.ordinal();
            boolean runs = state == LaunchState.READY || state == LaunchState.COOLDOWN;
            ControllerFront.show(this, runs, !runs && state != LaunchState.UNFORMED);
            syncDataHolder.markClientSyncFieldDirty("displayState");
        }
    }

    /**
     * Replaces the availability snapshot and tells the sync system to push it.
     *
     * <p>
     * Under LDLib this was an ITagSerializable/IContentChangeAware wrapper class, because LDLib could only
     * sync objects that reported their own changes. GregTech 8.0.0's sync system handles {@link CompoundTag}
     * as a first-class field type, so the wrapper is gone and the dirty flag is set explicitly here.
     */
    protected void setAvailability(CompoundTag tag) {
        this.availability = tag;
        syncDataHolder.markClientSyncFieldDirty("availability");
    }

    /** As {@link #setAvailability}, for the launch telemetry snapshot. */
    protected void setTelemetry(CompoundTag tag) {
        this.telemetry = tag;
        syncDataHolder.markClientSyncFieldDirty("telemetry");
    }

    // ---------------------------------------------------------------------------------------------
    // The missile-listener registration lived on the block entity because that was the object with a
    // level and a position; the machine now has both.
    // ---------------------------------------------------------------------------------------------

    public static final double MISSILE_LISTENER_RANGE = 512.0;

    @Override
    public ModularPanel<?> buildUI(PosGuiData data, PanelSyncManager syncManager, UISettings settings) {
        return MissileLauncherGui.build(this, data, syncManager, settings);
    }

    @Override
    public AABB getRenderBounds() {
        // The crane's boom and a missile on it reach out round the silo and well over its rim.
        float around = SiloLift.REACH + 12;
        return new AABB(launchPadPos()).inflate(around, 0, around).expandTowards(0, 2 * SiloLift.RIM, 0).expandTowards(0, -8, 0);
    }

    public void registerMissileListener() {
        if (level instanceof ServerLevel serverLevel) {
            MissileListenerData.get(serverLevel).register(getBlockPos(), this);
        }
    }

    public void deregisterMissileListener() {
        if (level instanceof ServerLevel serverLevel) {
            MissileListenerData.get(serverLevel).deregister(getBlockPos());
        }
    }

    @Override
    public Vec3 listenerCenter() {
        return Vec3.atCenterOf(getBlockPos());
    }

    @Override
    public double listenerRange() {
        return MISSILE_LISTENER_RANGE;
    }

    @Override
    public boolean listenerValid() {
        return !isRemoved() && isFormed();
    }

}
