package com.norwood.wfcore.powerline;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.norwood.wfcore.span.SpanEnds;
import org.jetbrains.annotations.Nullable;

/** Curve vs blocks: ground and anything within {@link Wire#clearance} of the sagged span. */
final class SpanClearance {

    /** Curve within {@code END_ZONE + clearance} of an end is exempt: mounts sit against pylons and walls. */
    static final float END_ZONE = 2.5f;
    private static final float STEP = 0.5f;

    record Obstruction(BlockPos pos, boolean unloaded) {}

    private SpanClearance() {}

    /** First chunk-unloaded or colliding block along the curve, in curve order. */
    @Nullable
    static Obstruction first(Level level, Span span, BlockPos holder) {
        float r = span.wire.clearance();
        Vec3[] samples = samples(span, holder);
        int reach = (int) Math.ceil(r);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (Vec3 s : samples) {
            int bx = (int) Math.floor(s.x), by = (int) Math.floor(s.y), bz = (int) Math.floor(s.z);
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dy = -reach; dy <= reach; dy++) {
                    for (int dz = -reach; dz <= reach; dz++) {
                        p.set(bx + dx, by + dy, bz + dz);
                        if (level.isOutsideBuildHeight(p)) continue;
                        if (!SpanEnds.full(level, p)) return new Obstruction(p.immutable(), true);
                        if (within(level, p, level.getBlockState(p), s, r)) return new Obstruction(p.immutable(), false);
                    }
                }
            }
        }
        return null;
    }

    /** Block at {@code pos} (as {@code state}) inside the clearance of {@code span}. */
    static boolean intrudes(Level level, BlockPos pos, BlockState state, Span span, BlockPos holder) {
        if (PowerLines.isPowerline(state)) return false;
        float r = span.wire.clearance();
        for (Vec3 s : samples(span, holder)) {
            if (within(level, pos, state, s, r)) return true;
        }
        return false;
    }

    private static boolean within(Level level, BlockPos p, BlockState state, Vec3 s, float r) {
        if (PowerLines.isPowerline(state)) return false;
        VoxelShape shape = state.getCollisionShape(level, p);
        if (shape.isEmpty()) return false;
        for (AABB box : shape.toAabbs()) {
            double dx = Math.max(Math.max(p.getX() + box.minX - s.x, 0), s.x - p.getX() - box.maxX);
            double dy = Math.max(Math.max(p.getY() + box.minY - s.y, 0), s.y - p.getY() - box.maxY);
            double dz = Math.max(Math.max(p.getZ() + box.minZ - s.z, 0), s.z - p.getZ() - box.maxZ);
            if (dx * dx + dy * dy + dz * dz < (double) r * r) return true;
        }
        return false;
    }

    private static Vec3[] samples(Span span, BlockPos holder) {
        Vec3 a = span.point(holder, 0), b = span.point(holder, 1);
        double zone = END_ZONE + span.wire.clearance();
        int n = Math.max(2, (int) Math.ceil(a.distanceTo(b) / STEP));
        Vec3[] out = new Vec3[n + 1];
        int k = 0;
        for (int i = 0; i <= n; i++) {
            Vec3 s = span.point(holder, (float) i / n);
            if (s.distanceTo(a) >= zone && s.distanceTo(b) >= zone) out[k++] = s;
        }
        return java.util.Arrays.copyOf(out, k);
    }
}
