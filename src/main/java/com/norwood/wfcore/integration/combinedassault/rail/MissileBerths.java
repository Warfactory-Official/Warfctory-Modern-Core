package com.norwood.wfcore.integration.combinedassault.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.common.machine.MissileBuildingStructure;
import com.norwood.wfcore.common.machine.MissileFactoryMachine;
import com.wf.combinedassault.rail.TrackBlock;
import com.wf.combinedassault.rail.car.RailCar;
import com.wf.combinedassault.vehicle.part.PartUnit;
import com.wf.combinedassault.weapon.part.MissileHolderUnit;
import com.wf.combinedassault.weapon.pojo.MissileSize;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Missile transporters in a missile factory's track lane. Touch only while {@link RailStations#isLoaded}. */
public final class MissileBerths {

    /** Blocks between the middles of car and lane, across and along; the car's own length is within the lane. */
    private static final double ACROSS = 0.6, ALONG = 3;
    private static final double STILL = 0.01, MOVED = 0.1, ALIGNED = 0.999;

    /** A free cradle; {@code at}: the middle of a missile in it, world. */
    public record Berth(UUID car, int slot, Vec3 at) {}

    /** {@code why}: key of what the crane waits for; null = {@code berth} is there. */
    public record Found(@Nullable Berth berth, @Nullable String why) {}

    private MissileBerths() {}

    /** Some transporter takes it. */
    public static boolean carried(ItemStack stack) {
        MissileSize size = MissileSize.of(stack);
        return size == MissileSize.MEDIUM || size == MissileSize.LARGE || size == MissileSize.HUGE;
    }

    public static Found find(ServerLevel level, MissileFactoryMachine factory, ItemStack round) {
        AABB lane = factory.getClearanceBox();
        String why = "no_transporter";
        for (RailCar car : level.getEntitiesOfClass(RailCar.class, lane, MissileBerths::carries)) {
            Vec3 at = factory.inHall(car.position());
            if (!car.isRailed() || Math.abs(at.x - MissileBuildingStructure.TRACK) > ACROSS ||
                    Math.abs(at.z - MissileBuildingStructure.LENGTH / 2.0) > ALONG) {
                why = "not_in_place";
                continue;
            }
            if (Math.abs(car.railSpeed()) > STILL) {
                why = "moving";
                continue;
            }
            if (!aligned(car, factory.along())) {
                why = "turned";
                continue;
            }
            for (int slot = 0; slot < car.getContainerSize(); slot++) {
                Vec3 berth = car.canPlaceItem(slot, round) ? station(car, slot) : null;
                if (berth != null) {
                    return blocked(level, lane) ? new Found(null, "blocked") : new Found(new Berth(car.getUUID(), slot, berth), null);
                }
            }
            why = "loaded";
        }
        return new Found(null, why);
    }

    /** Still there, and free. */
    public static boolean stays(ServerLevel level, Berth berth, ItemStack round) {
        return level.getEntity(berth.car) instanceof RailCar car && !car.isRemoved() && car.isRailed() && car.canPlaceItem(berth.slot, round) &&
                station(car, berth.slot) instanceof Vec3 at && at.distanceToSqr(berth.at) < MOVED * MOVED;
    }

    /** {@code round}: one; only while it {@link #stays}. */
    public static void load(ServerLevel level, Berth berth, ItemStack round) {
        ((RailCar) level.getEntity(berth.car)).setItem(berth.slot, round);
    }

    static boolean carries(RailCar car) {
        return car.getPartUnits().stream().anyMatch(MissileHolderUnit.class::isInstance);
    }

    /** Nose down the hall, as missiles are built. */
    private static boolean aligned(RailCar car, Direction along) {
        return car.getForward().multiply(1, 0, 1).normalize().dot(Vec3.atLowerCornerOf(along.getNormal())) > ALIGNED;
    }

    /** {@code slot}: of the car's hold, holder after holder. */
    private static @Nullable Vec3 station(RailCar car, int slot) {
        MissileHolderUnit.StationPose pose = pose(car, slot);
        return pose == null ? null : pose.origin();
    }

    /** {@code slot}: as for {@link #station}. */
    static MissileHolderUnit.@Nullable StationPose pose(RailCar car, int slot) {
        for (PartUnit<?> part : car.getPartUnits()) {
            if (part instanceof MissileHolderUnit holder) {
                if (slot < holder.getCapacity()) {
                    return holder.station(slot);
                }
                slot -= holder.getCapacity();
            }
        }
        return null;
    }

    /** Anything in the lane but track and trains. */
    private static boolean blocked(ServerLevel level, AABB lane) {
        AABB in = lane.deflate(0.01);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(in.getMinPosition()), BlockPos.containing(in.getMaxPosition()))) {
            var state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof TrackBlock) && !state.getCollisionShape(level, pos).isEmpty()) {
                return true;
            }
        }
        return !level.getEntities((Entity) null, in, EntitySelector.NO_SPECTATORS.and(entity -> entity.isPickable() &&
                !(entity instanceof RailCar) && !(entity.getRootVehicle() instanceof RailCar))).isEmpty();
    }
}
