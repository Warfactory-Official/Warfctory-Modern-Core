package com.norwood.wfcore.integration.combinedassault.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.common.machine.MissileLauncherMachine;
import com.norwood.wfcore.common.machine.SiloLift;
import com.wf.combinedassault.rail.car.RailCar;
import com.wf.combinedassault.weapon.part.MissileHolderUnit;
import com.wf.wflib.missile.api.MissileItem;
import com.wf.wflib.missile.api.MissileModels;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.UUID;

/** Loaded missile transporters in reach of a silo's crane. Touch only while {@link RailStations#isLoaded}. */
public final class SiloBerths {

    private static final double STILL = 0.01, MOVED = 0.1, LEVEL = 0.1;
    /** How far below the pad a transporter may stand. */
    private static final double BELOW = 4;

    /** {@code at}: middle of the missile, world; {@code heading}: of its nose, as in {@link SiloLift}. */
    public record Load(UUID car, int slot, ItemStack round, Vec3 at, float heading) {}

    /** {@code why}: key of what the crane waits for; both null = no missile about. */
    public record Found(@Nullable Load load, @Nullable String why) {}

    private SiloBerths() {}

    public static Found find(ServerLevel level, MissileLauncherMachine silo) {
        Vec3 pad = Vec3.atBottomCenterOf(silo.launchPadPos());
        double around = SiloLift.REACH + 12;
        AABB box = new AABB(pad, pad).inflate(around, 0, around).expandTowards(0, -BELOW, 0).expandTowards(0, SiloLift.RIM + 8, 0);
        String why = null;
        for (RailCar car : level.getEntitiesOfClass(RailCar.class, box, MissileBerths::carries)) {
            for (int slot = 0; slot < car.getContainerSize(); slot++) {
                ItemStack round = car.getItem(slot);
                MissileHolderUnit.StationPose pose = MissileLauncherMachine.isLaunchableMissile(round) ? MissileBerths.pose(car, slot) : null;
                if (pose == null) {
                    continue;
                }
                String wrong = wrong(level, car, pose, pad, ((MissileItem) round.getItem()).modelId());
                if (wrong == null) {
                    Vector3f nose = pose.forward();
                    return new Found(new Load(car.getUUID(), slot, round.copyWithCount(1), pose.origin(), SiloLift.angle(nose.x, nose.z)), null);
                }
                why = wrong;
            }
        }
        return new Found(null, why);
    }

    private static @Nullable String wrong(ServerLevel level, RailCar car, MissileHolderUnit.StationPose pose, Vec3 pad,
                                          ResourceLocation airframe) {
        if (!car.isRailed() || Math.abs(car.railSpeed()) > STILL) {
            return "moving";
        }
        Vec3 at = pose.origin(), off = at.subtract(pad);
        double away = off.horizontalDistance(), length = MissileModels.length(airframe);
        if (away < SiloLift.NEAREST || away > SiloLift.REACH || off.y < -BELOW || off.y > SiloLift.lifted((float) length) - 2 ||
                Math.abs(pose.forward().y) > LEVEL) {
            return "out_of_reach";
        }
        // Straight up from the car.
        Vec3 nose = new Vec3(pose.forward()).multiply(1, 0, 1).normalize(), side = new Vec3(nose.z, 0, -nose.x);
        double half = MissileModels.dimensions(airframe).x / 2;
        for (double along = -length / 2; along <= length / 2; along += 0.5) {
            for (int k = -2; k <= 2; k++) {
                if (top(level, at.add(nose.scale(along)).add(side.scale(half * k / 2))) > at.y) {
                    return "blocked";
                }
            }
        }
        // Over the rim, where boom and missile swing.
        int reach = (int) Math.ceil(SiloLift.REACH + length / 2);
        for (int x = -reach; x <= reach; x++) {
            for (int z = -reach; z <= reach; z++) {
                if (x * x + z * z <= reach * reach && top(level, pad.add(x, 0, z)) > pad.y + SiloLift.RIM) {
                    return "blocked";
                }
            }
        }
        return null;
    }

    /** Of whatever stands there; unloaded = open. */
    private static int top(ServerLevel level, Vec3 at) {
        BlockPos column = BlockPos.containing(at);
        return level.hasChunkAt(column) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ()) : Integer.MIN_VALUE;
    }

    /** Still there, with the same missile. */
    public static boolean stays(ServerLevel level, Load load) {
        return level.getEntity(load.car) instanceof RailCar car && !car.isRemoved() && car.getItem(load.slot).is(load.round.getItem()) &&
                MissileBerths.pose(car, load.slot) instanceof MissileHolderUnit.StationPose pose && pose.origin().distanceToSqr(load.at) < MOVED * MOVED;
    }

    /** Only while it {@link #stays}. */
    public static ItemStack take(ServerLevel level, Load load) {
        return ((RailCar) level.getEntity(load.car)).removeItem(load.slot, 1);
    }
}
