package com.norwood.wfcore.pipeline;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loaded owner spans by chunk column; immutable lists, replaced on write.
 * Gap: span whose owner chunk is unloaded is not indexed.
 */
final class PipeSpanIndex {

    record Entry(BlockPos a, BlockPos b, float radius) {

        Vec3 from() {
            return PipeSpan.mount(a);
        }

        Vec3 to() {
            return PipeSpan.mount(b);
        }

        boolean touches(BlockPos anchor) {
            return a.equals(anchor) || b.equals(anchor);
        }
    }

    private static final Map<ServerLevel, PipeSpanIndex> LEVELS = new ConcurrentHashMap<>();

    private final Map<Long, List<Entry>> chunks = new ConcurrentHashMap<>();

    static PipeSpanIndex of(ServerLevel level) {
        return LEVELS.computeIfAbsent(level, l -> new PipeSpanIndex());
    }

    static void forget(ServerLevel level) {
        LEVELS.remove(level);
    }

    void add(BlockPos a, BlockPos b, float radius) {
        Entry e = new Entry(a, b, radius);
        for (long c : columns(e.from(), e.to(), radius)) {
            chunks.compute(c, (k, list) -> {
                List<Entry> next = list == null ? new ArrayList<>() : new ArrayList<>(list);
                next.removeIf(x -> x.a.equals(a) && x.b.equals(b));
                next.add(e);
                return List.copyOf(next);
            });
        }
    }

    void remove(BlockPos a, BlockPos b) {
        for (long c : columns(PipeSpan.mount(a), PipeSpan.mount(b), 1)) {
            chunks.computeIfPresent(c, (k, list) -> {
                List<Entry> next = new ArrayList<>(list);
                next.removeIf(x -> x.a.equals(a) && x.b.equals(b));
                return next.isEmpty() ? null : List.copyOf(next);
            });
        }
    }

    List<Entry> near(AABB box) {
        List<Entry> out = new ArrayList<>();
        int x0 = (int) Math.floor(box.minX) >> 4, x1 = (int) Math.floor(box.maxX) >> 4;
        int z0 = (int) Math.floor(box.minZ) >> 4, z1 = (int) Math.floor(box.maxZ) >> 4;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                List<Entry> list = chunks.get(ChunkPos.asLong(x, z));
                if (list == null) continue;
                for (Entry e : list) if (!out.contains(e)) out.add(e);
            }
        }
        return out;
    }

    boolean isEmpty() {
        return chunks.isEmpty();
    }

    private static long[] columns(Vec3 a, Vec3 b, float radius) {
        int x0 = (int) Math.floor(Math.min(a.x, b.x) - radius) >> 4, x1 = (int) Math.floor(Math.max(a.x, b.x) + radius) >> 4;
        int z0 = (int) Math.floor(Math.min(a.z, b.z) - radius) >> 4, z1 = (int) Math.floor(Math.max(a.z, b.z) + radius) >> 4;
        long[] out = new long[(x1 - x0 + 1) * (z1 - z0 + 1)];
        int i = 0;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) out[i++] = ChunkPos.asLong(x, z);
        return out;
    }

    /** Closest distance between segments pq and rs. */
    static double segmentDistance(Vec3 p, Vec3 q, Vec3 r, Vec3 s) {
        Vec3 d1 = q.subtract(p), d2 = s.subtract(r), w = p.subtract(r);
        double a = d1.dot(d1), e = d2.dot(d2), f = d2.dot(w);
        double sc, tc;
        if (a <= 1e-9 && e <= 1e-9) return p.distanceTo(r);
        if (a <= 1e-9) {
            sc = 0;
            tc = clamp(f / e);
        } else {
            double c = d1.dot(w);
            if (e <= 1e-9) {
                tc = 0;
                sc = clamp(-c / a);
            } else {
                double b = d1.dot(d2), denom = a * e - b * b;
                sc = denom > 1e-9 ? clamp((b * f - c * e) / denom) : 0;
                tc = (b * sc + f) / e;
                if (tc < 0) {
                    tc = 0;
                    sc = clamp(-c / a);
                } else if (tc > 1) {
                    tc = 1;
                    sc = clamp((b - c) / a);
                }
            }
        }
        return p.add(d1.scale(sc)).distanceTo(r.add(d2.scale(tc)));
    }

    private static double clamp(double v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    /** Thick segment (radius r) vs box. */
    static boolean hits(Vec3 a, Vec3 b, float r, AABB box) {
        AABB grown = box.inflate(r);
        return grown.contains(a) || grown.contains(b) || grown.clip(a, b).isPresent();
    }
}
