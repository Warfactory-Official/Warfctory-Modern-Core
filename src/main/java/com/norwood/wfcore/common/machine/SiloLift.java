package com.norwood.wfcore.common.machine;

import net.minecraft.util.Mth;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The crane on a launch silo's rim taking a missile off a transporter: slews over it, lifts it clear of the rim, turns its nose to
 * the silo, tips it up, runs it in over the mouth, slews home with it and lowers it onto the pad.
 *
 * <p>Axes: the silo's axis at the pad block's bottom, y up, world directions. Angles: 0 = +z, {@code (sin, 0, cos)}.
 */
public final class SiloLift {

    /** Top of the structure; the pad's top. */
    public static final float RIM = MissileLauncherStructure.AISLES[0].length, PAD = 1;
    /** Of a missile's middle from the silo's axis. */
    public static final float NEAREST = 5, REACH = 11;
    /** Girders' underside over the rim, legs in. */
    public static final float LOW = 3.4F;
    /** Hinge of the grapple under the girders at its highest. */
    public static final float HANG = 1.2F;
    /** Hinge to a missile's skin. */
    public static final float GRIP = 0.35F;
    /** Magnets from the hinge, along the missile. */
    public static final float MAGNETS = 1.2F;

    /** Ticks by which it is over the missile, down on it, holds it. */
    private static final int OVER = 50, DOWN = 90;
    /** From here on the missile is the silo's. */
    public static final int TAKE = 95;
    private static final int UP = 150, OUT = 170, TURNED = 190, TIPPED = 230, IN = 260, HOME = 300;
    /** It stands on the pad; the crane is at rest. */
    public static final int SET = 360, END = 445;
    private static final int LET_GO = SET + 10, CLEAR = LET_GO + 40;

    /** Tail over the rim; the nearest missile's nose from the front legs while it turns; trolley at rest. */
    private static final float OVER_RIM = 0.9F, LEGS = 2.6F, PARK = 6;

    /**
     * @param from    middle of the missile on its transporter
     * @param heading of its nose
     * @param length  of the missile
     * @param depth   its middle line to the skin under the magnets
     * @param home    direction of the boom at rest
     */
    public record Job(Vector3f from, float heading, float length, float depth, float home) {}

    /**
     * @param slew    of the boom
     * @param girder  its underside
     * @param trolley from the axis
     * @param hinge   height of the grapple
     * @param heading of the grapple, along the missile
     * @param tilt    of the grapple, 1 = nose up
     */
    public record Crane(float slew, float girder, float trolley, float hinge, float heading, float tilt) {

        /** Boom -> silo. */
        public Matrix4f boom() {
            return new Matrix4f().rotateY(slew);
        }

        /** Grapple -> silo: hinge at 0, missile's nose +z, its skin {@link #GRIP} below. */
        public Matrix4f grapple() {
            return boom().translate(0, hinge, trolley).rotateY(heading - slew).rotateX(-Mth.HALF_PI * tilt);
        }

        /** Missile hanging on it -> silo: its middle at 0, nose +z. */
        public Matrix4f missile(float depth) {
            return grapple().translate(0, -depth - GRIP, 0);
        }
    }

    private SiloLift() {}

    public static float angle(double x, double z) {
        return (float) Math.atan2(x, z);
    }

    /** Height of the hinge with a missile of this length clear of the rim, either way up. */
    public static float lifted(float length) {
        return RIM + OVER_RIM + length / 2;
    }

    /** Missile standing on the pad, {@code up} over it -> silo. */
    public static Matrix4f standing(float length, float home, float up) {
        return new Matrix4f().translation(0, PAD + up + length / 2, 0).rotateY(home + Mth.PI).rotateX(-Mth.HALF_PI);
    }

    public static Crane parked(float home) {
        return new Crane(home, RIM + LOW, PARK, RIM + LOW - HANG, home + Mth.PI, 0);
    }

    public static Crane at(float tick, Job job) {
        float bearing = angle(job.from.x, job.from.z), away = (float) Math.hypot(job.from.x, job.from.z);
        float hold = job.depth + GRIP, top = lifted(job.length), tip = Math.max(away, job.length / 2 + LEGS);
        float there = turn(job.home, bearing), slew = job.home + there * (part(tick, 0, OVER) - part(tick, IN, HOME));
        float girder = RIM + Mth.lerp(part(tick, 0, OVER) - part(tick, CLEAR, END), LOW, Math.max(LOW, top + HANG - RIM));

        float trolley = Mth.lerp(part(tick, OVER / 3F, OVER), PARK, away);
        trolley = Mth.lerp(part(tick, UP, OUT), trolley, tip);
        trolley = Mth.lerp(part(tick, TIPPED, IN), trolley, hold);
        trolley = Mth.lerp(part(tick, CLEAR, END), trolley, PARK);

        float hinge = Mth.lerp(part(tick, OVER, DOWN), girder - HANG, job.from.y + hold);
        hinge = Mth.lerp(part(tick, TAKE + 5, UP), hinge, top);
        hinge = Mth.lerp(part(tick, HOME, SET), hinge, PAD + job.length / 2);
        hinge = Mth.lerp(part(tick, LET_GO, CLEAR), hinge, girder - HANG);

        float inward = bearing + Mth.PI;
        float heading = job.heading - turn(job.home + Mth.PI, job.heading) * (1 - part(tick, 0, OVER))
                + turn(job.heading, inward) * part(tick, UP + 5, TURNED) + (tick < IN ? 0 : slew - job.home - there);
        float tilt = part(tick, TURNED, TIPPED) - part(tick, CLEAR, END);
        return new Crane(slew, girder, trolley, hinge, heading, tilt);
    }

    /** Shortest way {@code from} one angle {@code to} another. */
    private static float turn(float from, float to) {
        return (float) Math.IEEEremainder(to - from, 2 * Math.PI);
    }

    private static float part(float tick, float from, float to) {
        float s = Mth.clamp((tick - from) / (to - from), 0, 1);
        return s * s * (3 - 2 * s);
    }
}
