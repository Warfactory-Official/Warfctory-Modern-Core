package com.norwood.wfcore.tessellate;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.fml.ModList;

/** Safe to load without Tessellate, unlike {@link RegionThreads}. */
public final class Regions {

    private static final boolean PRESENT = ModList.get().isLoaded("tessellate");

    private Regions() {}

    /** False if another region's thread may be changing what stands at {@code pos}. */
    public static boolean mayTouch(ServerLevel level, BlockPos pos) {
        return !PRESENT || !RegionThreads.isWorkerThread() || RegionThreads.owns(level, pos);
    }

    /** Runs {@code op} on the server thread at a later level tick head; for callers {@link #mayTouch} refused. */
    public static void onServerThread(String what, Runnable op) {
        RegionThreads.executeOnMain(what, op);
    }

    /** Server thread only, before touching what {@link #mayTouch} refused: waits until no region ticks {@code pos}. */
    public static void lease(ServerLevel level, BlockPos pos) {
        if (PRESENT) RegionThreads.lease(level, ChunkPos.asLong(pos));
    }
}
