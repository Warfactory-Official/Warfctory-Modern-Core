package com.norwood.wfcore.pipeline;

import com.gregtechceu.gtceu.common.block.FluidPipeBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.pipeline.client.PipelinesClient;
import com.norwood.wfcore.span.SpanColumns;
import com.norwood.wfcore.span.Segments;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loaded owner spans, server and client level; client entries = rendered runs.
 * Gap: span whose owner chunk is unloaded is not indexed.
 */
public final class PipeSpanIndex {

    /** {@code a} = owner; {@code segments} read off the owner thread (contact burn): racy, stale tank ok. */
    public record Entry(BlockPos a, BlockPos b, FluidPipeBlock pipe, PipeNode[] segments) {

        public float radius() {
            return pipe.pipeType.getThickness() / 2f;
        }

        public Vec3 from() {
            return PipeSpan.mount(a);
        }

        public Vec3 to() {
            return PipeSpan.mount(b);
        }

        /** Excludes {@code segments}: client re-sync rebuilds nodes, visual must not. */
        @Override
        public boolean equals(Object o) {
            return o instanceof Entry e && a.equals(e.a) && b.equals(e.b) && pipe == e.pipe;
        }

        @Override
        public int hashCode() {
            return (a.hashCode() * 31 + b.hashCode()) * 31 + pipe.hashCode();
        }

        boolean touches(BlockPos anchor) {
            return a.equals(anchor) || b.equals(anchor);
        }
    }

    public record Link(BlockPos a, BlockPos b) {}

    private static final Map<Level, PipeSpanIndex> LEVELS = new ConcurrentHashMap<>();

    private final SpanColumns<Link, Entry> columns = new SpanColumns<>();
    private final boolean client;

    private PipeSpanIndex(boolean client) {
        this.client = client;
    }

    static PipeSpanIndex of(Level level) {
        return LEVELS.computeIfAbsent(level, l -> new PipeSpanIndex(l.isClientSide));
    }

    static void forget(Level level) {
        LEVELS.remove(level);
        if (level.isClientSide) PipelinesClient.forget(level);
    }

    void add(Level level, BlockPos a, BlockPos b, FluidPipeBlock pipe, PipeNode[] segments) {
        Entry e = new Entry(a, b, pipe, segments);
        Link key = new Link(a, b);
        columns.add(key, e, e.from(), e.to(), e.radius());
        if (client) PipelinesClient.runAdded(level, key, e);
    }

    void remove(Level level, BlockPos a, BlockPos b) {
        Link key = new Link(a, b);
        columns.remove(key);
        if (client) PipelinesClient.runRemoved(level, key);
    }

    List<Entry> near(AABB box) {
        return columns.near(box);
    }

    boolean isEmpty() {
        return columns.isEmpty();
    }

    static double segmentDistance(Vec3 p, Vec3 q, Vec3 r, Vec3 s) {
        return Segments.closest(p, q, r, s)[2];
    }

    /** Thick segment (radius r) vs box. */
    static boolean hits(Vec3 a, Vec3 b, float r, AABB box) {
        AABB grown = box.inflate(r);
        return grown.contains(a) || grown.contains(b) || grown.clip(a, b).isPresent();
    }
}
