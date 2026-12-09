package com.norwood.wfcore.powerline;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import com.norwood.wfcore.span.SpanColumns;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Loaded owner-end spans ({@link Span#owner}), server and client level. */
final class WireSpanIndex {

    record Entry(BlockPos holder, Span span) {}

    private record Link(BlockPos holder, int node, BlockPos other, int otherNode) {}

    private static final Map<Level, WireSpanIndex> LEVELS = new ConcurrentHashMap<>();

    private final SpanColumns<Link, Entry> columns = new SpanColumns<>();

    static WireSpanIndex of(Level level) {
        return LEVELS.computeIfAbsent(level, l -> new WireSpanIndex());
    }

    static void forget(Level level) {
        LEVELS.remove(level);
    }

    void add(BlockPos holder, Span s) {
        columns.add(new Link(holder, s.node, s.other, s.otherNode), new Entry(holder, s),
                s.point(holder, 0), s.point(holder, 1), 1);
    }

    void remove(BlockPos holder, Span s) {
        columns.remove(new Link(holder, s.node, s.other, s.otherNode));
    }

    List<Entry> near(AABB box) {
        return columns.near(box);
    }
}
