package com.norwood.wfcore.power.grid.client;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;

import com.norwood.wfcore.common.data.WFBlocks;

/** Oil tank and bushings on the roof, cooling fins on the flanks, warning plates. */
final class LargeTransformerRenderer extends AccentRenderer {

    LargeTransformerRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    void accents(MultiblockControllerMachine controller, float partialTick, Painter painter) {
        Direction front = controller.getFrontFacing();
        Direction right = front.getCounterClockWise();
        BlockPos centre = controller.getBlockPos().relative(front.getOpposite());
        Block casing = WFBlocks.ALUMINIUM_SHEET_CASING.get();
        for (Direction flank : new Direction[] { right, right.getOpposite() }) {
            for (int along = -1; along <= 1; along++) {
                painter.onFace(GridClient.FINS, centre.relative(flank).relative(front, along), flank, casing);
            }
            painter.onFace(GridClient.WARNING, centre.relative(front).relative(flank), front, casing);
        }
        painter.onFace(GridClient.WARNING, centre.relative(front.getOpposite()), front.getOpposite(), casing);

        BlockPos roof = centre.above();
        for (int across = -1; across <= 1; across++) {
            painter.onTop(GridClient.BUSHING, roof.relative(right, across), front, casing);
        }
        BlockPos back = roof.relative(front.getOpposite());
        boolean clear = true;
        for (int across = -1; across <= 1; across++) {
            BlockPos at = back.relative(right, across);
            clear &= painter.is(at, casing) && painter.free(at.above());
        }
        if (clear) painter.draw(GridClient.TANK, back.above(), front);
    }

    @Override
    public AABB getRenderBoundingBox(BlockEntity entity) {
        return new AABB(entity.getBlockPos()).inflate(4);
    }
}
