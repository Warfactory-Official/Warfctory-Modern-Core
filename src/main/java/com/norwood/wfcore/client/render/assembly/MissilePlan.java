package com.norwood.wfcore.client.render.assembly;

import net.minecraft.util.Mth;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * Order a lying missile goes together in: rings from tail to nose, each in {@link #PANELS} panels round its axis, then
 * what is hinged on the body. A pure function of progress 0..1. Coordinates: the model's, +y = nose, -z = up.
 */
final class MissilePlan {

    /** Ring length, blocks: a plate of the cutter. */
    static final float RING = 0.9F;
    /** Share of the build in which the body is whole, and all of it. */
    static final float BODY = 0.8F, WHOLE = 0.96F;
    /** To a ring, the lower ones first. The cutter's plates are too small to come on one by one. */
    private static final int PANELS = 4;
    /** Share of a ring's time one panel takes to its place. */
    private static final float FLIGHT = 0.45F;
    /** Blocks a part comes in from: off the axis, ahead of its place, at least this much above it. */
    private static final float ASIDE = 1.1F, AHEAD = 0.35F, ABOVE = 0.35F;
    /** Clear on either side of the axis, blocks. */
    static final float CLEAR = 3;
    /** Share of its way in which a part grows to full size. */
    private static final float GROWING = 0.25F;

    final int rings;
    private final float[] start;
    private final float[] end;
    private final Vector3f[] from;

    /**
     * @param centres of every part
     * @param fitted  per part: hinged on the body
     * @param axis    the missile's, x and z
     * @param room    blocks beside the whole missile
     */
    MissilePlan(Vector3f[] centres, boolean[] fitted, Vector3f axis, float room) {
        int n = centres.length;
        start = new float[n];
        end = new float[n];
        from = new Vector3f[n];
        TreeMap<Integer, TreeMap<Integer, List<Integer>>> body = new TreeMap<>();
        List<List<Integer>> hinged = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            float x = centres[i].x - axis.x, z = centres[i].z - axis.z;
            if (fitted[i]) {
                hinged.add(List.of(i));
                from[i] = aside((float) Math.atan2(z, x), room);
            } else {
                int panel = Math.floorMod(Mth.floor(Math.atan2(z, x) / Mth.TWO_PI * PANELS), PANELS);
                body.computeIfAbsent(Mth.floor(centres[i].y / RING), k -> new TreeMap<>())
                        .computeIfAbsent(panel, k -> new ArrayList<>()).add(i);
                from[i] = aside((panel + 0.5F) * Mth.TWO_PI / PANELS, room);
            }
        }
        rings = body.size();
        float whole = hinged.isEmpty() ? WHOLE : BODY;
        int ring = 0;
        for (TreeMap<Integer, List<Integer>> panels : body.values()) {
            share(List.copyOf(panels.values()), whole * ring / rings, whole * (ring + 1) / rings);
            ring++;
        }
        share(hinged, whole, WHOLE);
    }

    private static Vector3f aside(float angle, float room) {
        float most = Mth.clamp(room, 0, ASIDE);
        return new Vector3f(Mth.clamp(ASIDE * Mth.cos(angle), -most, most), AHEAD, Math.min(ASIDE * Mth.sin(angle), -ABOVE));
    }

    private void share(List<List<Integer>> panels, float from, float to) {
        int n = panels.size();
        float flight = (to - from) * (n == 1 ? 1 : FLIGHT);
        for (int k = 0; k < n; k++) {
            float begin = n == 1 ? from : from + (to - from - flight) * k / (n - 1);
            for (int part : panels.get(k)) {
                start[part] = begin;
                end[part] = begin + flight;
            }
        }
    }

    boolean there(int part, float progress) {
        return progress >= end[part];
    }

    /** {@code out}: the part's shift from its place, scaled about {@code centre}; zero = not there yet. */
    Matrix4f place(int part, Vector3f centre, float progress, Matrix4f out) {
        if (progress <= start[part]) {
            return out.scaling(0);
        }
        float t = Mth.clamp((progress - start[part]) / (end[part] - start[part]), 0, 1), off = 1 - ease(t);
        return out.translation(from[part].x * off + centre.x, from[part].y * off + centre.y, from[part].z * off + centre.z)
                .scale(ease(t / GROWING));
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
