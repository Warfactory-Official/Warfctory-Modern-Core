package com.norwood.wfcore.power.grid.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.common.data.GTBlocks;

import com.norwood.wfcore.power.grid.FlowMeter;

/**
 * Coil windows on the faces without the controller, a coil crown over the superconductor, insulators at the corners.
 * The cores glow and pulse with the load, faster the higher it is, and are dark without one.
 */
final class ActiveTransformerRenderer extends AccentRenderer {

    ActiveTransformerRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    void accents(MultiblockControllerMachine controller, float partialTick, Painter painter) {
        Direction front = controller.getFrontFacing();
        BlockPos centre = controller.getBlockPos().relative(front.getOpposite());
        Block casing = GTBlocks.HIGH_POWER_CASING.get();
        float load = ((FlowMeter) controller).wfcore$load() / 100f;
        float glow = 0;
        if (load > 0) {
            float time = (painter.time() % 24_000) + partialTick;
            glow = 0.7f + 0.15f * load + 0.15f * Mth.sin(time * (0.08f + 0.12f * load));
        }

        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (side == front) continue;
            BlockPos at = centre.relative(side);
            BlockPos out = at.relative(side);
            if (!painter.is(at, casing) || !painter.free(out)) continue;
            int light = LevelRenderer.getLightColor(painter.level(), out);
            painter.draw(GridClient.WINDOW, at, side, 0, 1, 1, 1, light, Sheets.cutoutBlockSheet());
            core(painter, GridClient.WINDOW_CORE, at, side, glow, light);
            painter.draw(GridClient.WINDOW_GLASS, at, side, 0, 1, 1, 1, light, Sheets.translucentCullBlockSheet());
        }

        BlockPos crown = centre.above();
        if (painter.is(crown, casing) && painter.free(crown.above())) {
            painter.draw(GridClient.DOME, crown.above(), front);
            core(painter, GridClient.DOME_CORE, crown.above(), front, glow,
                    LevelRenderer.getLightColor(painter.level(), crown.above()));
        }
        for (int x = -1; x <= 1; x += 2) {
            for (int z = -1; z <= 1; z += 2) {
                painter.onTop(GridClient.INSULATOR, crown.offset(x, 0, z), front, casing);
            }
        }
    }

    private static void core(Painter painter, ModelResourceLocation model, BlockPos cell, Direction side, float glow,
                             int light) {
        if (glow > 0) {
            painter.draw(model, cell, side, 0, glow, glow, glow, FULL_BRIGHT, Sheets.cutoutBlockSheet());
        } else {
            painter.draw(model, cell, side, 0, 0.18f, 0.2f, 0.26f, light, Sheets.cutoutBlockSheet());
        }
    }

    @Override
    public AABB getRenderBoundingBox(BlockEntity entity) {
        return new AABB(entity.getBlockPos()).inflate(4);
    }
}
