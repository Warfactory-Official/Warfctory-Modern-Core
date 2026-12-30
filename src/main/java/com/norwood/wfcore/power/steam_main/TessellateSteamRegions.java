package com.norwood.wfcore.power.steam_main;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import com.norwood.wfcore.tessellate.RegionThreads;

final class TessellateSteamRegions implements SteamRegions {

    @Override
    public boolean worker() {
        return RegionThreads.isWorkerThread();
    }

    @Override
    public boolean owns(ServerLevel level, BlockPos pos) {
        return RegionThreads.owns(level, pos);
    }

    @Override
    public void lease(ServerLevel level, BlockPos pos) {
        RegionThreads.lease(level, ChunkPos.asLong(pos));
    }
}
