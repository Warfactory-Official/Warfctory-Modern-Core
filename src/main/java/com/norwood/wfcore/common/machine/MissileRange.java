package com.norwood.wfcore.common.machine;

import net.minecraft.world.phys.Vec3;

import com.wf.wflib.missile.api.MissileFlight;
import com.wf.wflib.missile.api.MissileMotor;
import com.wf.wflib.missile.api.MissilePreset;
import org.jetbrains.annotations.Nullable;

/** How far a full tank carries a missile, flown as WfLib flies it. Short by the ground it covers while climbing;
 * evasive boosts burn extra, unforeseen. */
public final class MissileRange {

    private static final double DIVE_SPEED = 8;
    private static final double JOIN_FRACTION = 0.45;

    private MissileRange() {}

    /** Blocks, level, straight at the target. */
    public static double of(MissilePreset preset, Vec3 muzzle) {
        return of(preset.fuelTicks(), preset.cruiseSpeed(), cruiseY(preset, muzzle), muzzle);
    }

    static double of(int fuel, double speed, double cruiseY, Vec3 muzzle) {
        return Math.max(0, fuel - ticks(speed, cruiseY, muzzle, muzzle, null, 0)) * speed;
    }

    /** Blocks short of {@code target}; 0 = gets there. {@code approach}: from the target to the side it comes in from, null = straight. */
    public static double missing(MissilePreset preset, Vec3 muzzle, Vec3 target, @Nullable Vec3 approach, double joinCap) {
        return missing(preset.fuelTicks(), preset.cruiseSpeed(), cruiseY(preset, muzzle), muzzle, target, approach, joinCap);
    }

    static double missing(int fuel, double speed, double cruiseY, Vec3 muzzle, Vec3 target, @Nullable Vec3 approach, double joinCap) {
        return Math.max(0, ticks(speed, cruiseY, muzzle, target, approach, joinCap) - fuel) * speed;
    }

    /** Up, along, down. */
    private static double ticks(double speed, double cruiseY, Vec3 muzzle, Vec3 target, @Nullable Vec3 approach, double joinCap) {
        double climb = Math.max(0, cruiseY - muzzle.y) / MissileMotor.governedSpeed(MissileFlight.ascentSpeedFor(speed), 1, 0);
        double dive = Math.max(0, cruiseY - target.y) / DIVE_SPEED;
        return climb + path(muzzle, target, approach, joinCap) / speed + dive;
    }

    /** Level blocks: straight, or by way of the point where it turns in, as WfLib's approach stage flies it. */
    private static double path(Vec3 from, Vec3 to, @Nullable Vec3 approach, double joinCap) {
        double straight = Math.hypot(to.x - from.x, to.z - from.z);
        if (approach == null) {
            return straight;
        }
        double join = Math.clamp(straight * JOIN_FRACTION, MissileLauncherMachine.MIN_APPROACH_JOIN_CAP, joinCap);
        return Math.hypot(to.x + approach.x * join - from.x, to.z + approach.z * join - from.z) + join;
    }

    private static double cruiseY(MissilePreset preset, Vec3 muzzle) {
        return preset.highAltitude() ? preset.altitudeParam() : muzzle.y + preset.altitudeParam();
    }
}
