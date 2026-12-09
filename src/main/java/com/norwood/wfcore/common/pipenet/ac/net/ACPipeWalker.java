package com.norwood.wfcore.common.pipenet.ac.net;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.pipenet.IPipeNode;
import com.gregtechceu.gtceu.api.pipenet.PipeNetWalker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

import com.norwood.wfcore.api.capability.IACEnergyContainer;
import com.norwood.wfcore.common.capability.WFCapabilities;
import com.norwood.wfcore.common.pipenet.ac.ACPipeBlockEntity;
import com.norwood.wfcore.common.pipenet.ac.ACPipeProperties;
import org.apache.commons.lang3.ArrayUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Branching walk of an AC cable net: one route per AC input beside any pipe, with the path's thinnest throughput. */
public class ACPipeWalker extends PipeNetWalker<ACPipeBlockEntity, ACPipeProperties, ACPipeNet> {

    @Nullable
    public static List<ACRoutePath> createNetData(ACPipeNet net, BlockPos sourcePipe) {
        try {
            ACPipeWalker walker = new ACPipeWalker(net, sourcePipe, 1, new ArrayList<>());
            walker.traversePipeNet();
            return walker.routes;
        } catch (Exception e) {
            GTCEu.LOGGER.error("error while creating net data for the AC net", e);
            return null;
        }
    }

    private final List<ACRoutePath> routes;
    private ACPipeBlockEntity[] pipes = {};
    private long minThroughput = Long.MAX_VALUE;

    protected ACPipeWalker(ACPipeNet net, BlockPos sourcePipe, int walkedBlocks, List<ACRoutePath> routes) {
        super(net, sourcePipe, walkedBlocks);
        this.routes = routes;
    }

    @NotNull
    @Override
    protected PipeNetWalker<ACPipeBlockEntity, ACPipeProperties, ACPipeNet> createSubWalker(ACPipeNet net,
                                                                                            Direction facingToNextPos,
                                                                                            BlockPos nextPos,
                                                                                            int walkedBlocks) {
        ACPipeWalker walker = new ACPipeWalker(net, nextPos, walkedBlocks, routes);
        walker.pipes = pipes;
        walker.minThroughput = minThroughput;
        return walker;
    }

    @Override
    protected Class<ACPipeBlockEntity> getBasePipeClass() {
        return ACPipeBlockEntity.class;
    }

    @Override
    protected void checkPipe(ACPipeBlockEntity pipeTile, BlockPos pos) {
        pipes = ArrayUtils.add(pipes, pipeTile);
        minThroughput = Math.min(minThroughput, pipeTile.getNodeData().throughput);
    }

    @Override
    protected void checkNeighbour(ACPipeBlockEntity pipeNode, BlockPos pipePos, Direction faceToNeighbour,
                                  @Nullable BlockEntity neighbourTile) {
        if (neighbourTile == null || neighbourTile instanceof IPipeNode<?, ?>) return;
        IACEnergyContainer handler = neighbourTile.getLevel().getCapability(WFCapabilities.CAPABILITY_AC_ENERGY,
                neighbourTile.getBlockPos(), faceToNeighbour.getOpposite());
        if (handler != null && handler.inputsAC(faceToNeighbour.getOpposite())) {
            routes.add(new ACRoutePath(pipePos.immutable(), faceToNeighbour, pipes, getWalkedBlocks(), minThroughput));
        }
    }
}
