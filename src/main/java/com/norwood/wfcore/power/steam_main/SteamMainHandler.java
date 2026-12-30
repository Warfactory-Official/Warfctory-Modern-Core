package com.norwood.wfcore.power.steam_main;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import org.jetbrains.annotations.Nullable;

record SteamMainHandler(SteamMainBlockEntity pipe, @Nullable BlockPos neighbour) implements IFluidHandler {

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        return FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        return (int) SteamMainContent.THROUGHPUT.get();
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return SteamNet.carries(stack);
    }

    @Override
    public int fill(FluidStack stack, FluidAction action) {
        if (!(pipe.getLevel() instanceof ServerLevel level) || pipe.isRemoved()) return 0;
        SteamNet net = LevelSteamNet.getOrCreate(level).getNetFromPos(pipe.getBlockPos());
        return net == null ? 0 : net.push(level, stack, neighbour, action);
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        return FluidStack.EMPTY;
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        return FluidStack.EMPTY;
    }
}
