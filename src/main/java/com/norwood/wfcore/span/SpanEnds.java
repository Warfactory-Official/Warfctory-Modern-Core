package com.norwood.wfcore.span;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;

import com.wf.wflib.physics.api.PhysicsStep;
import com.wf.wflib.physics.api.RegionHost;
import com.wf.wflib.core.api.RegionLease;

/**
 * Span ends may lie in different Tessellate regions (pipes uncapped; pylon nets chain).
 * Far-end state is mutated only by the thread ticking it; no region host => inline.
 */
public final class SpanEnds {

    private SpanEnds() {}

    /** Chunk of {@code pos} at FULL, never loading it. {@link Level#isLoaded} = ticket => may precede FULL. */
    public static boolean full(Level level, BlockPos pos) {
        return level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false) != null;
    }

    /** Server thread: blocks until the region ticking {@code pos} is idle. Other threads / no Tessellate: no-op. */
    public static void lease(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) RegionLease.leaseArea(server, new AABB(pos));
    }

    /** {@code op} on the thread ticking {@code pos}: inline when owned, on main (after {@link #lease}) or without a host; else queued to the owner. */
    public static void atOwner(Level level, BlockPos pos, Runnable op) {
        RegionHost host = PhysicsStep.regionHost();
        if (host == null || !(level instanceof ServerLevel server)) {
            op.run();
        } else if (host.currentRegion() < 0) {
            lease(level, pos);
            op.run();
        } else {
            host.runOnOwner(server, pos.immutable(), op);
        }
    }
}
