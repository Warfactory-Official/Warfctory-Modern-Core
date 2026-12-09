package com.norwood.wfcore.pipeline;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

/**
 * Straight pipe run, stored on both anchors; {@code length} = items = virtual pipe blocks.
 * {@code segments} != null only on the owner ({@code holder < other}); segment 0 touches the owner.
 */
final class PipeSpan {

    final BlockPos other;
    final int length;
    @Nullable
    final PipeNode[] segments;
    /** No-hub end only: virtual stub in the host face, slot 0 = host, 1 = run. Host thread. */
    @Nullable
    PipeNode face;

    PipeSpan(BlockPos other, int length, @Nullable PipeNode[] segments) {
        this.other = other;
        this.length = length;
        this.segments = segments;
    }

    static boolean owner(BlockPos holder, BlockPos other) {
        return holder.compareTo(other) < 0;
    }

    static Vec3 mount(BlockPos anchor) {
        return Vec3.atCenterOf(anchor);
    }
}
