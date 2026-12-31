package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.modifier.ModifierFunction;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.norwood.wfcore.common.item.PackagedVehicleItem;
import com.norwood.wfcore.common.machine.LightGroundVehicleFactoryMachine;
import com.norwood.wfcore.integration.combinedassault.VehicleGate;
import com.wf.wflib.drone.api.DroneDispatcher;
import com.wf.wflib.drone.api.DroneDispatchers;
import com.wf.wflib.drone.api.DroneEntity;
import com.wf.wflib.drone.api.DroneMission;
import com.wf.wflib.drone.api.DroneState;
import com.wf.wflib.drone.api.DroneTracker;
import com.wf.wflib.drone.api.SimDrone;
import com.wf.wflib.drone.api.SimDroneManager;
import com.wf.wflib.recon.api.ReconOwners;
import org.jetbrains.annotations.Nullable;

/**
 * Aircraft too large for a hall, built on open ground in front of the machine by drones of the owner's Drone Ports. A drone
 * is an entity on its way only; at work it is a {@link LentDrone}, placed by the client from the build's progress.
 */
public class AssemblySiteMachine extends LightGroundVehicleFactoryMachine {

    /** One lifts, two work. */
    public static final int CREW = 3;
    public static final int MOST_CREWS = 6;
    /** Ticks the drones take from their work to {@link #gate}. */
    public static final int LEAVE = 180;
    static final int RANGE = 128;
    /** Machine to aircraft. */
    private static final int APRON = 6;
    /** Beside the wing tips: loads. */
    private static final double YARD = 7, ENDS = 2;
    private static final double AIRSPACE = 8;
    /** Length + span a crew is enough for. */
    private static final double PER_CREW = 30;
    private static final int INTERVAL = 5;
    private static final int RECHECK = 40;
    /** The crew waits this long for the next build. */
    private static final int LINGER = 200;
    private static final double ON_STATION = 4;
    private static final double SPACING = 5;
    private static final String KEY = "wfcore.assembly_site.", IDS = "Ids";

    /** Vehicle asked for, "" = none. */
    @SaveField
    @SyncToClient
    private String wanted = "";
    @SaveField
    @SyncToClient
    private int crews;
    @SaveField
    @SyncToClient
    private CompoundTag lent = new CompoundTag();
    @SaveField
    @SyncToClient
    private boolean leaving;
    /** On their way here: {@link #IDS}. A bare ListTag field does not save. */
    @SaveField
    private CompoundTag inbound = new CompoundTag();

    private @Nullable CompoundTag read;
    private List<LentDrone> drones = List.of();
    private @Nullable Component hold;
    private long asked = Long.MIN_VALUE / 2;
    private long left;
    private boolean blocked = true;
    private long checked = Long.MIN_VALUE / 2;

    public AssemblySiteMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    /** Fewer crews than it could use: slower. */
    static ModifierFunction pace(MetaMachine machine, GTRecipe recipe) {
        ResourceLocation id = product(recipe);
        return machine instanceof AssemblySiteMachine site && site.crews > 0 && id != null
                ? ModifierFunction.builder().durationMultiplier((double) site.full(id) / site.crews).build() : ModifierFunction.IDENTITY;
    }

    private static @Nullable ResourceLocation product(GTRecipe recipe) {
        return RecipeHelper.getOutputItems(recipe).stream().map(PackagedVehicleItem::getVehicleId).filter(Objects::nonNull).findFirst().orElse(null);
    }

    //////////////////// place; same on both sides ////////////////////

    public @Nullable ResourceLocation wanted() {
        return wanted.isEmpty() ? null : ResourceLocation.parse(wanted);
    }

    public int crews() {
        return crews;
    }

    public boolean leaving() {
        return leaving;
    }

    public List<LentDrone> drones() {
        if (read != lent) {
            read = lent;
            drones = LentDrone.load(lent);
        }
        return drones;
    }

    /** Nose away from the machine. */
    @Override
    public float getSpawnYaw() {
        return getFrontFacing().toYRot();
    }

    @Override
    public BlockPos getSpawnPos(@Nullable ResourceLocation vehicle) {
        Direction front = getFrontFacing(), side = front.getClockWise();
        AABB hull = VehicleGate.bounds(vehicle, Vec3.ZERO, getSpawnYaw());
        double tail = front.getAxisDirection() == Direction.AxisDirection.POSITIVE ? hull.min(front.getAxis()) : -hull.max(front.getAxis());
        double off = hull.getCenter().get(side.getAxis()) * side.getAxisDirection().getStep();
        return getBlockPos().below().relative(front, APRON + Mth.ceil(-tail)).relative(side, -(int) Math.round(off));
    }

    /** The finished aircraft. */
    private AABB hull(@Nullable ResourceLocation vehicle) {
        return VehicleGate.bounds(vehicle, Vec3.atBottomCenterOf(getSpawnPos(vehicle)), getSpawnYaw());
    }

    @Override
    protected AABB spawnFootprint(@Nullable ResourceLocation vehicle) {
        return hull(vehicle);
    }

    @Override
    public AABB getClearanceBox() {
        ResourceLocation vehicle = wanted();
        if (vehicle == null) {
            return super.getClearanceBox();
        }
        boolean along = getFrontFacing().getAxis() == Direction.Axis.X;
        return hull(vehicle).inflate(along ? ENDS : YARD, 0, along ? YARD : ENDS).expandTowards(0, AIRSPACE, 0);
    }

    /** Drone {@code k} comes and goes here: rows over the tail. */
    public Vec3 gate(int k) {
        AABB box = getClearanceBox();
        Direction front = getFrontFacing(), side = front.getClockWise();
        Vec3 middle = Vec3.atCenterOf(getBlockPos()).relative(front, APRON / 2.0 - k / CREW * SPACING);
        return new Vec3(middle.x, box.maxY, middle.z).relative(side, (k % CREW - 1) * SPACING);
    }

    private int full(ResourceLocation vehicle) {
        AABB hull = hull(vehicle);
        return Math.clamp((int) Math.round((hull.getXsize() + hull.getZsize()) / PER_CREW), 1, MOST_CREWS);
    }

    //////////////////// build ////////////////////

    @Override
    public @Nullable Component startRefusal(GTRecipe recipe) {
        ResourceLocation vehicle = product(recipe);
        if (vehicle == null || !VehicleGate.isKnown(vehicle)) {
            return null;
        }
        asked = getLevel().getGameTime();
        if (!vehicle.toString().equals(wanted)) {
            wanted = vehicle.toString();
            hold = null;
            checked = Long.MIN_VALUE / 2;
            changed("wanted");
        }
        if (blocked()) {
            AABB box = getClearanceBox();
            return Component.translatable(KEY + "blocked", Mth.ceil(box.getXsize()), Mth.ceil(box.getZsize()), Mth.ceil(box.getYsize()));
        }
        if (leaving) {
            return Component.translatable(KEY + "leaving");
        }
        return crews > 0 && drones().size() >= CREW * crews ? null : hold == null ? Component.translatable(KEY + "calling") : hold;
    }

    private boolean blocked() {
        long now = getLevel().getGameTime();
        if (now - checked >= RECHECK) {
            checked = now;
            AABB box = getClearanceBox();
            blocked = !loaded(box) || !getLevel().noCollision(null, box.contract(0, -0.01, 0)) || !isSpawnClear((ServerLevel) getLevel(), hull(wanted()));
        }
        return blocked;
    }

    private boolean loaded(AABB box) {
        return getLevel().hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ));
    }

    /** Open ground: animals and drops wander in. */
    @Override
    protected boolean isSpawnClear(ServerLevel level, AABB footprint) {
        return level.noCollision(footprint) && level.getEntities((Entity) null, footprint, EntitySelector.NO_SPECTATORS.and(entity ->
                !(entity instanceof Mob || entity instanceof ItemEntity || entity instanceof ExperienceOrb || entity instanceof Projectile ||
                        entity instanceof DroneEntity))).isEmpty();
    }

    @Override
    public boolean isDeployBlocked(@Nullable GTRecipe recipe) {
        ResourceLocation vehicle = recipe == null ? null : product(recipe);
        return vehicle != null && VehicleGate.isKnown(vehicle) && blocked();
    }

    @Override
    protected void tryDeploy() {
        super.tryDeploy();
        if (getOffsetTimer() % INTERVAL == 0) {
            crew((ServerLevel) getLevel());
        }
    }

    //////////////////// drones ////////////////////

    private void crew(ServerLevel level) {
        retire(level, false);
        long now = level.getGameTime();
        if (leaving) {
            if (now - left >= LEAVE || now < left) {
                sendHome(level);
            }
            return;
        }
        boolean building = !getRecipeLogic().isIdle(), waiting = now - asked < LINGER;
        if (building || waiting) {
            meet(level);
        }
        if (!building && waiting && !blocked) {
            muster(level);
        } else if (!building && !waiting) {
            callOff(level);
            if (!drones().isEmpty()) {
                leaving = true;
                left = now;
                changed("leaving");
            } else if (!wanted.isEmpty()) {
                wanted = "";
                crews = 0;
                changed("wanted");
                changed("crews");
            }
        }
    }

    /** Client: takes over from the entity while both are there. */
    private void retire(ServerLevel level, boolean all) {
        for (LentDrone lent : drones()) {
            if ((all || level.getGameTime() - lent.since() >= INTERVAL) && DroneTracker.byId(level, lent.id()) instanceof DroneEntity drone) {
                drone.discard();
            }
        }
    }

    /** Nose of a drone at {@code gate}, about to leave: angle from +z to +x. */
    public static double homeward(Vec3 gate, Vec3 home) {
        return Math.atan2(home.x - gate.x, home.z - gate.z);
    }

    /** Takes over who has arrived; forgets who was shot down or called back. */
    private void meet(ServerLevel level) {
        if (inbound().isEmpty()) {
            return;
        }
        ListTag still = new ListTag();
        List<LentDrone> here = new ArrayList<>(drones());
        for (Tag tag : inbound()) {
            UUID id = NbtUtils.loadUUID(tag);
            if (DroneTracker.byId(level, id) instanceof DroneEntity drone) {
                DroneState state = drone.flight().getDroneState();
                Vec3 to = drone.route().getDestination();
                if (!state.powered() && !(state == DroneState.IDLE && !drone.parked()) || state == DroneState.EXFIL || state == DroneState.LANDING) {
                    continue;
                }
                if (state == DroneState.SURVEIL && to != null && drone.stock() != null
                        && drone.position().subtract(to).horizontalDistance() < ON_STATION) {
                    here.add(new LentDrone(id, drone.getModelId(), drone.stock(), drone.battery().charge(), drone.route().getExfil(), drone.position(),
                            level.getGameTime()));
                    drone.setStock(null);
                    continue;
                }
                still.add(tag);
            } else if (simulated(level, id)) {
                still.add(tag);
            }
        }
        if (here.size() != drones().size()) {
            lent = LentDrone.save(here);
            changed("lent");
        }
        if (still.size() != inbound().size()) {
            inbound(still);
        }
    }

    private ListTag inbound() {
        return inbound.getList(IDS, Tag.TAG_INT_ARRAY);
    }

    private void inbound(ListTag ids) {
        inbound = new CompoundTag();
        inbound.put(IDS, ids);
        setChanged();
    }

    private static boolean simulated(ServerLevel level, UUID id) {
        for (SimDrone drone : SimDroneManager.tier(level).view()) {
            if (id.equals(drone.id)) {
                return true;
            }
        }
        return false;
    }

    /** As many whole crews as the ports have drones for. */
    private void muster(ServerLevel level) {
        List<DronePortMachine> ports = ports(level);
        int have = drones().size() + inbound().size(), ready = ports.stream().mapToInt(DroneBaseMachine::flyable).sum();
        int now = Math.min(full(wanted()), (have + ready) / CREW);
        if (now != crews) {
            crews = now;
            changed("crews");
        }
        if (now == 0) {
            hold = ports.isEmpty() ? Component.translatable(KEY + "no_port", RANGE) : Component.translatable(KEY + "no_drones", CREW, have + ready);
            return;
        }
        hold = Component.translatable(KEY + "coming", drones().size(), CREW * now);
        for (DronePortMachine port : ports) {
            if (have >= CREW * now) {
                return;
            }
            DroneEntity drone = port.lend(gate(have), getClearanceBox().getYsize() + SPACING, have % CREW == 0);
            if (drone != null) {
                ListTag ids = inbound();
                ids.add(NbtUtils.createUUID(drone.getUUID()));
                inbound(ids);
                have++;
            }
        }
    }

    private List<DronePortMachine> ports(ServerLevel level) {
        UUID own = ReconOwners.owningAt(level, getBlockPos());
        List<DronePortMachine> ports = new ArrayList<>();
        for (DroneDispatcher one : DroneDispatchers.loaded(level)) {
            if (one instanceof DronePortMachine port && port.isFormed() && DroneDispatchers.permits(own, port) &&
                    port.dispatchPos().closerThan(getBlockPos(), RANGE)) {
                ports.add(port);
            }
        }
        ports.sort(Comparator.comparingDouble(port -> port.dispatchPos().distSqr(getBlockPos())));
        return ports;
    }

    private void sendHome(ServerLevel level) {
        retire(level, true);
        List<LentDrone> all = drones();
        for (int k = 0; k < all.size(); k++) {
            LentDrone lent = all.get(k);
            DroneMission run = new DroneMission();
            run.modelId = lent.model();
            run.stock = List.of(lent.stock());
            run.exfil = lent.home();
            run.oneDeck = true;
            run.cruiseAltitude = getClearanceBox().getYsize() + SPACING;
            DroneEntity drone = run.spawn(level, gate(k), 0, 0, 1);
            drone.battery().setCharge(lent.charge());
            drone.setHeadingRadians((float) homeward(gate(k), lent.home()));
            // recall() refuses the idle; a mission's destination is 0 0 0 unless set.
            drone.route().setDestination(null);
            drone.flight().setState(DroneState.EXFIL);
        }
        lent = new CompoundTag();
        leaving = false;
        crews = 0;
        changed("lent");
        changed("leaving");
        changed("crews");
    }

    private void changed(String field) {
        syncDataHolder.markClientSyncFieldDirty(field);
        setChanged();
    }

    private void callOff(ServerLevel level) {
        for (Tag id : inbound()) {
            if (DroneTracker.byId(level, NbtUtils.loadUUID(id)) instanceof DroneEntity drone) {
                drone.recall(drone.route().getExfil());
            }
        }
        inbound(new ListTag());
    }

    private void release() {
        if (getLevel() instanceof ServerLevel level) {
            callOff(level);
            if (!drones().isEmpty()) {
                sendHome(level);
            }
        }
    }

    /** Runs on chunk unload too: there the drones stay saved with the machine. */
    @Override
    public void invalidateStructure(String substructureName) {
        if (!isRemoved()) {
            release();
        }
        super.invalidateStructure(substructureName);
    }

    @Override
    public void onMachineDestroyed() {
        release();
        super.onMachineDestroyed();
    }
}
