package com.norwood.wfcore.client.render.assembly;

import net.minecraft.util.Mth;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * A stand of the rocket assembly hall under a lying missile, in hall coordinates.
 *
 * @param tall   which model
 * @param saddle height of the saddle, {@code spread} of a pad from the middle: as modelled, before {@code size}
 * @param lean   of the pads towards the middle, radians
 */
record MissileStand(boolean tall, float x, float z, float size, float saddle, float spread, float lean) {

    static final float FLOOR = 1;
    /** As modelled: pads over the saddle, their lean, their width to either side and length along the missile. */
    static final float PAD = 0.5F, LEAN = (float) Math.toRadians(35);
    private static final float ACROSS = 0.33F, ALONG = 0.38F;
    /** As modelled: top of the posts, and the saddle's lowest place. */
    private static final float TALL_TOP = 2.88F, LOW_TOP = 2, LOWEST = 0.8F;
    /** Of the models; half the hall is half the size, but the missiles lie as high as they did. */
    private static final float SIZE = 0.6F;
    /** Blocks between the middles of two. */
    private static final float APART = 1.1F;
    /** Share of a missile's length wanted between them. */
    private static final float SPAN = 0.42F;
    /** What a stand out of its place costs, by the share of the length; TAIL: the first parts to come would hang in the air. */
    private static final float TAIL = 8, MADE_WAY = 6, OFF = 2;

    /** Without a missile. */
    static List<MissileStand> waiting() {
        float z = 13;
        return List.of(new MissileStand(true, MissilePlan.MID, z, SIZE, 2, 0.6F, LEAN), new MissileStand(true, MissilePlan.MID, z + 5, SIZE, 2, 0.6F, LEAN));
    }

    private float top() {
        return tall ? TALL_TOP : LOW_TOP;
    }

    /** In it, or nearer than {@code room} blocks. */
    boolean solid(float px, float py, float pz, float room) {
        float x = Math.abs(px - this.x) / size, y = (py - FLOOR) / size, z = Math.abs(pz - this.z) / size, r = room / size;
        if (z > 0.78F + r || y > top() + 1 + r || x > 1.5F + r) {
            return false;
        }
        if (y < 0.56F + r) {
            return true;
        }
        if (x > 1.06F - r && x < 1.44F + r && z < 0.19F + r && y < top() + r || x < 1.44F + r && z < 0.25F + r && Math.abs(y - saddle) < 0.19F + r) {
            return true;
        }
        float dx = x - spread, dy = y - saddle - PAD, sin = Mth.sin(lean), cos = Mth.cos(lean);
        float over = dy * cos - dx * sin, across = dx * cos + dy * sin;
        return z < ALONG + r && Math.abs(across) < ACROSS + r && over < r && over > -0.3F - r;
    }

    /** Blocks from a pad's face, where one is below or above it; else NaN. */
    float gap(Vector3f p) {
        float dx = Math.abs(p.x - x) / size - spread, dy = (p.y - FLOOR) / size - saddle - PAD;
        float across = dx * Mth.cos(lean) + dy * Mth.sin(lean);
        return Math.abs(p.z - z) / size < ALONG && Math.abs(across) < ACROSS ? (dy * Mth.cos(lean) - dx * Mth.sin(lean)) * size : Float.NaN;
    }

    MissileStand to(MissileStand next, float s) {
        return new MissileStand(s < 0.5F ? tall : next.tall, Mth.lerp(s, x, next.x), Mth.lerp(s, z, next.z), Mth.lerp(s, size, next.size),
                Mth.lerp(s, saddle, next.saddle), Mth.lerp(s, spread, next.spread), Mth.lerp(s, lean, next.lean));
    }

    /**
     * Stands for a missile: one near its tail, one under its front, where there is bare round body.
     *
     * @param body points of its skin, without what is hinged on it
     * @param flat its belly is
     * @param trouble of putting it together over this stand, 0 = none
     */
    static List<MissileStand> under(List<Vector3f> body, Vector3f axis, boolean flat, ToDoubleFunction<MissileStand> trouble) {
        float tail = Float.MAX_VALUE, nose = -Float.MAX_VALUE;
        for (Vector3f p : body) {
            tail = Math.min(tail, p.z);
            nose = Math.max(nose, p.z);
        }
        float length = nose - tail;
        List<MissileStand> all = new ArrayList<>();
        List<Float> costs = new ArrayList<>();
        for (float z = tail + 0.2F; z <= nose - 0.2F; z += 0.05F) {
            float at = z;
            List<Vector3f> near = body.stream().filter(p -> Math.abs(p.z - at) < 0.5F).toList();
            MissileStand best = null;
            float least = Float.MAX_VALUE;
            for (float size : new float[]{SIZE, 0.55F, 0.65F, 0.5F, 0.7F, 0.45F}) {
                for (boolean tall : new boolean[]{true, false}) {
                    MissileStand stand = fitted(near, axis, flat, tall, z, size);
                    float cost = stand == null ? Float.MAX_VALUE : stand.misfit(near) + 2 * Math.abs(size - SIZE);
                    if (cost < least) {
                        least = cost;
                        best = stand;
                    }
                }
            }
            if (best != null) {
                all.add(best);
                costs.add(least + (float) trouble.applyAsDouble(best));
            }
        }
        List<MissileStand> out = new ArrayList<>();
        float[] wanted = length < 2.5F * APART ? new float[]{0.5F} : new float[]{0.16F, 0.7F};
        for (float each : wanted) {
            // Fins can keep the first well up the body: the other makes way.
            float share = out.isEmpty() ? each : Math.max(each, (out.getFirst().z - tail) / length + SPAN);
            MissileStand best = null;
            float least = Float.MAX_VALUE;
            for (int i = 0; i < all.size(); i++) {
                MissileStand stand = all.get(i);
                float at = (stand.z - tail) / length, cost = costs.get(i) + (share < 0.5F && at > share ? TAIL : share > each ? MADE_WAY : OFF) * Math.abs(at - share);
                // It would tip over.
                if (share < 0.5F && at > 0.45F || share > 0.5F && at < 0.55F) {
                    cost += 1000;
                }
                if (cost < least && out.stream().allMatch(o -> stand.z - o.z > APART)) {
                    least = cost;
                    best = stand;
                }
            }
            if (best != null) {
                out.add(best);
            }
        }
        return out;
    }

    /** Its pads on the skin; null = it does not go that high or low. */
    private static @Nullable MissileStand fitted(List<Vector3f> near, Vector3f axis, boolean flat, boolean tall, float z, float size) {
        float lean = flat ? 0 : LEAN, sin = Mth.sin(lean), cos = Mth.cos(lean);
        float spread = 0.6F, height = 0;
        for (int i = 0; i < 4; i++) {
            float out = -Float.MAX_VALUE, middle = spread * cos - (i == 0 ? 0 : height * sin);
            if (i == 0 && !flat) {
                middle = 0;
            }
            for (Vector3f p : near) {
                // From the axis towards the pad, and along its face.
                float x = Math.abs(p.x - axis.x), y = p.y - axis.y;
                if (Math.abs(p.z - z) < ALONG * size && Math.abs((x * cos + y * sin) / size - middle) < ACROSS) {
                    out = Math.max(out, x * sin - y * cos);
                }
            }
            if (out < 0) {
                return null;
            }
            // Pads meet in the middle under a thin one.
            spread = flat ? 0.6F : Math.max(0.31F, out / size * sin);
            height = (out / size - sin * spread) / cos;
        }
        float saddle = (axis.y - FLOOR) / size - height - PAD;
        return saddle < LOWEST || saddle > (tall ? TALL_TOP : LOW_TOP) - 0.22F ? null : new MissileStand(tall, axis.x, z, size, saddle, spread, lean);
    }

    /** Skin in the stand, and off its pads. */
    private float misfit(List<Vector3f> near) {
        int in = 0, on = 0;
        float off = 0;
        for (Vector3f p : near) {
            in += solid(p.x, p.y, p.z, -0.03F) ? 1 : 0;
            float gap = gap(p);
            // The far side of the missile is over the pads too.
            if (gap < 0.25F) {
                on++;
                off += Math.abs(gap);
            }
        }
        return 0.3F * in + (on == 0 ? 10 : 8 * off / on) + Math.max(0, spread - 0.8F);
    }
}
