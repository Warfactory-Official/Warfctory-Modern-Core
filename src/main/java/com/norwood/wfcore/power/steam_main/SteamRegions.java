package com.norwood.wfcore.power.steam_main;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import org.jetbrains.annotations.Nullable;

interface SteamRegions {

    SteamRegions NONE = new SteamRegions() {};

    default boolean worker() {
        return false;
    }

    default boolean owns(ServerLevel level, BlockPos pos) {
        return true;
    }

    @Nullable
    default IFluidHandler lookup(ServerLevel level, BlockPos pos, Direction face) {
        return level.getCapability(Capabilities.FluidHandler.BLOCK, pos, face);
    }

    default void lease(ServerLevel level, BlockPos pos) {}
}
