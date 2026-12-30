package com.norwood.wfcore.reactor.crane;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import com.norwood.wfcore.tessellate.Regions;

/** Region threading as the crane sees it; a seam for game tests. */
interface CraneRegions {

    default boolean mayTouch(ServerLevel level, BlockPos pos) {
        return Regions.mayTouch(level, pos);
    }

    default void onServerThread(String what, Runnable op) {
        Regions.onServerThread(what, op);
    }

    default void lease(ServerLevel level, BlockPos pos) {
        Regions.lease(level, pos);
    }
}
