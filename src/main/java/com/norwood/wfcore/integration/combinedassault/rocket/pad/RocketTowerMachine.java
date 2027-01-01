package com.norwood.wfcore.integration.combinedassault.rocket.pad;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.wf.combinedassault.rail.car.RailCar;
import com.wf.combinedassault.rocket.RocketVehicle;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Access arm and two platforms: at the rocket while the pad holds one with engines off and no erector car is
 * near, else parked.
 */
public class RocketTowerMachine extends MultiblockControllerMachine {

    /** Ticks of the whole travel. */
    static final int TRAVEL = 60;
    /**
     * Off the pad's axis, level: an erector car this near parks the parts. Its raised load reaches the tower from
     * about 27; the rest is room to park in while it drives in.
     */
    static final double ERECTOR_RANGE = 64;
    private static final int LOOK = 10;
    /** Where riders of a moving part are set down: the fixed landing behind it. */
    private static final int LANDING_X = 3, LANDING_Z = -8;

    @SaveField
    @SyncToClient
    private boolean deployed;
    /** Walkway blocks stand in their cells. */
    @SaveField
    private boolean walk;
    /** 0 = parked, 1 = at the rocket. */
    private float travel, travelBefore;
    private boolean erector;
    /** Client: the first tick takes the synced position as is. */
    private boolean placed;

    public RocketTowerMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!isRemote()) {
            travel = travelBefore = deployed ? 1 : 0;
            subscribeServerTick(this::tickTower);
        }
    }

    /** 0 = parked, 1 = deployed; both sides. */
    public float travel(float partial) {
        return Mth.lerp(partial, travelBefore, travel);
    }

    /** Server: where the parts are going. */
    public boolean deployed() {
        return deployed;
    }

    boolean walkSolid() {
        return deployed && travel == 1;
    }

    private void move() {
        travelBefore = travel;
        travel = Mth.approach(travel, deployed ? 1 : 0, 1F / TRAVEL);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        if (!placed) {
            placed = true;
            travel = deployed ? 1 : 0;
        }
        move();
    }

    private void tickTower() {
        ServerLevel level = (ServerLevel) getLevel();
        if (walk != isFormed()) {
            setWalk(level, isFormed());
        }
        boolean want = wanted(level);
        if (want != deployed) {
            deployed = want;
            if (!want) {
                clearRiders(level);
            }
            syncDataHolder.markClientSyncFieldDirty("deployed");
            setChanged();
        }
        move();
    }

    /** Parts at the rocket stay there over what cannot be seen yet after a load. */
    private boolean wanted(ServerLevel level) {
        boolean look = (level.getGameTime() + getBlockPos().asLong()) % LOOK == 0;
        if (!isFormed() || !deployed && !look) {
            return false;
        }
        BlockPos at = world(PadLayout.PAD.controller);
        if (!level.isLoaded(at)) {
            return deployed;
        }
        if (!(level.getBlockEntity(at) instanceof RocketPadMachine pad) || pad.getFrontFacing() != getFrontFacing()
                || !pad.isFormed() || pad.pad().held() == null) {
            return false;
        }
        if (!(level.getEntity(pad.pad().held()) instanceof RocketVehicle rocket)) {
            return deployed;
        }
        if (rocket.firing()) {
            return false;
        }
        if (look) {
            erector = erectorNear(level, pad.base());
        }
        return !erector;
    }

    private static boolean erectorNear(ServerLevel level, Vec3 axis) {
        AABB around = AABB.ofSize(axis, 2 * ERECTOR_RANGE, 24, 2 * ERECTOR_RANGE);
        return !level.getEntitiesOfClass(RailCar.class, around,
                car -> car.erector() != null && car.position().subtract(axis).horizontalDistance() < ERECTOR_RANGE).isEmpty();
    }

    BlockPos world(BlockPos cell) {
        return PadLayout.TOWER.world(getBlockPos(), getFrontFacing(), cell);
    }

    AABB bounds() {
        return PadLayout.TOWER.bounds(getBlockPos(), getFrontFacing()).inflate(2, 0, 2);
    }

    /** Everyone on a walkway about to move goes to the landing of its level. */
    private void clearRiders(ServerLevel level) {
        Direction front = getFrontFacing();
        List<BlockPos> floors = new ArrayList<>();
        for (WalkCell cell : WalkCell.ALL) {
            if (cell.floor()) {
                floors.add(PadLayout.TOWER.world(getBlockPos(), front, cell.cell()));
            }
        }
        Set<Entity> riders = new HashSet<>();
        for (BlockPos floor : floors) {
            // A body over the edge of a cell still stands on it.
            AABB over = new AABB(floor.getX(), floor.getY() + 0.8, floor.getZ(), floor.getX() + 1, floor.getY() + 3, floor.getZ() + 1);
            for (Entity entity : level.getEntities((Entity) null, over, EntitySelector.NO_SPECTATORS)) {
                if (entity.getY() > floor.getY() + 0.8 && entity.getVehicle() == null && riders.add(entity)) {
                    BlockPos landing = world(new BlockPos(LANDING_X, layoutY(floor) + 1, LANDING_Z));
                    entity.teleportTo(landing.getX() + 0.5, landing.getY(), landing.getZ() + 0.5);
                    entity.resetFallDistance();
                }
            }
        }
    }

    private int layoutY(BlockPos world) {
        return world.getY() - getBlockPos().getY() + PadLayout.TOWER.controller.getY();
    }

    private void setWalk(ServerLevel level, boolean stand) {
        walk = stand;
        Direction front = getFrontFacing();
        for (int i = 0; i < WalkCell.ALL.size(); i++) {
            BlockPos at = world(WalkCell.ALL.get(i).cell());
            if (stand ? level.getBlockState(at).isAir() : level.getBlockState(at).is(RocketPad.WALKWAY.get())) {
                level.setBlock(at, stand ? WalkwayBlock.state(RocketPad.WALKWAY.get(), i, front) : Blocks.AIR.defaultBlockState(),
                        Block.UPDATE_CLIENTS);
            }
        }
        setChanged();
    }

    @Override
    public void onMachineDestroyed() {
        super.onMachineDestroyed();
        if (getLevel() instanceof ServerLevel level && walk) {
            clearRiders(level);
            setWalk(level, false);
        }
    }

    /** What the pad's blast leaves: the controller and the frames of the foot. */
    List<BlockPos> stay() {
        List<BlockPos> out = new ArrayList<>();
        out.add(getBlockPos());
        for (BlockPos cell : PadLayout.TOWER.cells("frame")) {
            if (cell.getY() < 4) {
                out.add(world(cell));
            }
        }
        return out;
    }

    void wreck(ServerLevel level) {
        List<BlockPos> go = new ArrayList<>(PadLayout.TOWER.cells("fence", "tower_floor", "stair_ascending_north",
                "stair_ascending_south", "stair_ascending_west", "stair_ascending_east", "energy_hatch"));
        PadLayout.TOWER.cells("frame").stream().filter(cell -> cell.getY() >= 4).forEach(go::add);
        deployed = false;
        travel = travelBefore = 0;
        syncDataHolder.markClientSyncFieldDirty("deployed");
        go.forEach(cell -> level.setBlock(world(cell), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));
        setWalk(level, false);
    }
}
