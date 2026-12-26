package com.norwood.wfcore.rack;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

/**
 * Front of a rack in pixels: x to the viewer's right, y down, both from its top left corner; z out of the front.
 * {@code slot} -1 = the shelf itself.
 */
public record RackAim(int shelf, int slot, double distance, double x) {

    public static final int SHELVES = 4;
    public static final int SLOTS = 3;
    /** A shelf's travel. */
    public static final int TRAVEL = 30;
    public static final int SHELF_TOP = 13;
    public static final int SHELF_PITCH = 8;
    public static final int SHELF_HEIGHT = 7;
    /** {@link #shelf} of the display over the shelves. */
    public static final int DISPLAY = -1;
    private static final int CARD_PITCH = 15;
    /** Degrees each shelf's front drops once out, about its lower back edge: the upper two stand over eye height. */
    private static final int[] TILT = { 40, 25, 0, 0 };

    public static boolean tilts(int shelf) {
        return TILT[shelf] > 0;
    }

    /** Radians. */
    public static float tilt(int shelf, float share) {
        return (float) Math.toRadians(TILT[shelf] * share);
    }

    public static Direction right(Direction front) {
        return front.getCounterClockWise();
    }

    private static Vec3 local(Vec3 rel, Direction front) {
        Direction right = right(front);
        return new Vec3(rel.x * right.getStepX() + rel.z * right.getStepZ(), -rel.y,
                rel.x * front.getStepX() + rel.z * front.getStepZ()).scale(16);
    }

    /** World position of a point of the front. */
    public static Vec3 point(BlockPos controller, Direction front, double x, double y, double z) {
        return Vec3.atCenterOf(controller).add(Vec3.atLowerCornerOf(right(front).getNormal()).scale((x - 24) / 16))
                .add(Vec3.atLowerCornerOf(front.getNormal()).scale((z + 8) / 16)).add(0, (8 - y) / 16, 0);
    }

    /** {@link #point} of a shelf, {@code y} and {@code z} as they are before it tilts. */
    public static Vec3 point(BlockPos controller, Direction front, int shelf, float tilt, double x, double y, double z) {
        int hinge = SHELF_TOP + SHELF_PITCH * shelf + SHELF_HEIGHT;
        double sin = Math.sin(tilt(shelf, tilt)), cos = Math.cos(tilt(shelf, tilt));
        return point(controller, front, x, hinge + (y - hinge) * cos + z * sin, z * cos - (y - hinge) * sin);
    }

    private static Vec3 untilt(Vec3 at, int hinge, float tilt) {
        double sin = Math.sin(tilt), cos = Math.cos(tilt), y = at.y - hinge;
        return new Vec3(at.x, hinge + y * cos - at.z * sin, y * sin + at.z * cos);
    }

    /**
     * @param out  how far each shelf stands out, px
     * @param tilt share of each shelf's {@link #tilt}
     */
    @Nullable
    public static RackAim at(BlockPos controller, Direction front, float[] out, float[] tilt, Vec3 eye, Vec3 look, double reach) {
        Vec3 start = local(eye.subtract(Vec3.atCenterOf(controller)), front).add(24, 8, -8);
        Vec3 end = start.add(local(look, front).scale(reach));
        Vec3 glass = new AABB(0, 0, -1, 48, SHELF_TOP, 0).clip(start, end).orElse(null);
        RackAim nearest = glass == null ? null : new RackAim(DISPLAY, -1, glass.distanceTo(start) / 16, glass.x);
        for (int k = 0; k < SHELVES; k++) {
            int top = SHELF_TOP + SHELF_PITCH * k;
            float angle = tilt(k, tilt[k]);
            Vec3 from = untilt(start, top + SHELF_HEIGHT, angle), to = untilt(end, top + SHELF_HEIGHT, angle);
            AABB box = new AABB(1, top, -1, 47, top + SHELF_HEIGHT, out[k]);
            Vec3 hit = box.clip(from, to).orElse(null);
            if (hit == null) {
                continue;
            }
            double distance = hit.distanceTo(from) / 16;
            if (nearest == null || distance < nearest.distance) {
                boolean above = hit.y < top + 1e-3 && hit.z > 0 && hit.z < out[k] - 1;
                nearest = new RackAim(k, above ? Math.clamp((int) ((hit.x - 1) / CARD_PITCH), 0, SLOTS - 1) : -1, distance, hit.x);
            }
        }
        return nearest;
    }

    /** What shelf {@code k} sweeps on its way out, world space. */
    static AABB swept(BlockPos controller, Direction front, int k) {
        Direction right = right(front);
        double top = SHELF_TOP + SHELF_PITCH * k;
        Vec3 centre = Vec3.atCenterOf(controller), side = Vec3.atLowerCornerOf(right.getNormal()), ahead = Vec3.atLowerCornerOf(front.getNormal());
        Vec3 a = centre.add(side.scale(-23 / 16.0)).add(ahead.scale(8.1 / 16)).add(0, (8 - top) / 16, 0);
        Vec3 b = centre.add(side.scale(23 / 16.0)).add(ahead.scale((8.0 + TRAVEL) / 16)).add(0, (8 - top - SHELF_HEIGHT - TRAVEL * Math.sin(tilt(k, 1))) / 16, 0);
        return new AABB(a, b);
    }
}
