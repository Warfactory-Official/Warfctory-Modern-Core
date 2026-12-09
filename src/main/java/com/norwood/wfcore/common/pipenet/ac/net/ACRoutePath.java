package com.norwood.wfcore.common.pipenet.ac.net;

import com.gregtechceu.gtceu.api.pipenet.IRoutePath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import com.norwood.wfcore.api.capability.IACEnergyContainer;
import com.norwood.wfcore.common.capability.WFCapabilities;
import com.norwood.wfcore.common.pipenet.ac.ACPipeBlockEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Route from one cable to an AC input beside {@code targetPipePos}; {@code minThroughput} = thinnest cable on it. */
public class ACRoutePath implements IRoutePath<IACEnergyContainer> {

    private final BlockPos targetPipePos;
    private final Direction targetFacing;
    private final ACPipeBlockEntity[] path;
    private final int distance;
    private final long minThroughput;

    public ACRoutePath(BlockPos targetPipePos, Direction targetFacing, ACPipeBlockEntity[] path, int distance,
                       long minThroughput) {
        this.targetPipePos = targetPipePos;
        this.targetFacing = targetFacing;
        this.path = path;
        this.distance = distance;
        this.minThroughput = minThroughput;
    }

    @Override
    public BlockPos getTargetPipePos() {
        return targetPipePos;
    }

    @NotNull
    @Override
    public Direction getTargetFacing() {
        return targetFacing;
    }

    @Override
    public int getDistance() {
        return distance;
    }

    public ACPipeBlockEntity[] getPath() {
        return path;
    }

    public long getMinThroughput() {
        return minThroughput;
    }

    @Nullable
    @Override
    public IACEnergyContainer getHandler(Level level) {
        return level.getCapability(WFCapabilities.CAPABILITY_AC_ENERGY,
                targetPipePos.relative(targetFacing), targetFacing.getOpposite());
    }
}
