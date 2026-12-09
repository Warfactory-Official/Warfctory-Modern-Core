package com.norwood.wfcore.span;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Segments by chunk column crossed (not bounding box: unbounded spans); lists immutable, replaced on write. */
public final class SpanColumns<K, V> {

    private record Placed<V>(V value, long[] columns) {}

    private final Map<Long, List<V>> chunks = new ConcurrentHashMap<>();
    private final Map<K, Placed<V>> placed = new ConcurrentHashMap<>();

    /** Idempotent per key. */
    public void add(K key, V value, Vec3 a, Vec3 b, double pad) {
        remove(key);
        long[] cols = columns(a, b, pad);
        placed.put(key, new Placed<>(value, cols));
        for (long c : cols) {
            chunks.compute(c, (k, list) -> {
                List<V> next = list == null ? new ArrayList<>(1) : new ArrayList<>(list);
                next.add(value);
                return List.copyOf(next);
            });
        }
    }

    public void remove(K key) {
        Placed<V> p = placed.remove(key);
        if (p == null) return;
        for (long c : p.columns) {
            chunks.computeIfPresent(c, (k, list) -> {
                List<V> next = new ArrayList<>(list);
                next.remove(p.value);
                return next.isEmpty() ? null : List.copyOf(next);
            });
        }
    }

    public List<V> near(AABB box) {
        int x0 = (int) Math.floor(box.minX) >> 4, x1 = (int) Math.floor(box.maxX) >> 4;
        int z0 = (int) Math.floor(box.minZ) >> 4, z1 = (int) Math.floor(box.maxZ) >> 4;
        if (x0 == x1 && z0 == z1) {
            List<V> list = chunks.get(ChunkPos.asLong(x0, z0));
            return list == null ? List.of() : list;
        }
        List<V> out = new ArrayList<>();
        Set<V> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                List<V> list = chunks.get(ChunkPos.asLong(x, z));
                if (list == null) continue;
                for (V v : list) if (seen.add(v)) out.add(v);
            }
        }
        return out;
    }

    public boolean isEmpty() {
        return placed.isEmpty();
    }

    /** XZ footprint of {@code ab} grown by {@code pad}; samples <= 1 block apart, pad corners each. */
    static long[] columns(Vec3 a, Vec3 b, double pad) {
        double dx = b.x - a.x, dz = b.z - a.z;
        int steps = Math.max(1, (int) Math.ceil(Math.sqrt(dx * dx + dz * dz)));
        LongLinkedOpenHashSet out = new LongLinkedOpenHashSet();
        for (int i = 0; i <= steps; i++) {
            double x = a.x + dx * i / steps, z = a.z + dz * i / steps;
            int cx0 = (int) Math.floor(x - pad) >> 4, cx1 = (int) Math.floor(x + pad) >> 4;
            int cz0 = (int) Math.floor(z - pad) >> 4, cz1 = (int) Math.floor(z + pad) >> 4;
            for (int cx = cx0; cx <= cx1; cx++) for (int cz = cz0; cz <= cz1; cz++) out.add(ChunkPos.asLong(cx, cz));
        }
        return out.toLongArray();
    }
}
