package com.norwood.wfcore.power.grid.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.PowerSubstationMachine;

import com.norwood.wfcore.power.grid.ChargeGauge;

/** Charge gauge up the front, from the controller to the roof: four lamps a block, lit from the bottom. */
final class SubstationRenderer extends AccentRenderer {

    private static final int LAMPS = 4;

    SubstationRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    void accents(MultiblockControllerMachine controller, float partialTick, Painter painter) {
        Direction front = controller.getFrontFacing();
        if (front.getAxis() == Direction.Axis.Y) return;
        BlockPos base = controller.getBlockPos();
        int height = 0;
        BlockPos.MutableBlockPos at = base.mutable().move(Direction.UP);
        while (height <= PowerSubstationMachine.MAX_BATTERY_LAYERS + 1 &&
                (painter.is(at, GTBlocks.CASING_PALLADIUM_SUBSTATION.get()) ||
                        painter.is(at, GTBlocks.CASING_LAMINATED_GLASS.get()))) {
            height++;
            at.move(Direction.UP);
        }
        int charge = ((ChargeGauge) controller).wfcore$charge();
        int lit = (int) Math.ceil(height * LAMPS * charge / 100.0);
        for (int block = 0; block < height; block++) {
            BlockPos cell = base.above(block + 1);
            BlockPos out = cell.relative(front);
            if (!painter.free(out)) continue;
            int light = LevelRenderer.getLightColor(painter.level(), out);
            painter.draw(GridClient.GAUGE, cell, front, 0, 1, 1, 1, light, Sheets.cutoutBlockSheet());
            for (int lamp = 0; lamp < LAMPS; lamp++) {
                float up = lamp / (float) LAMPS;
                if (block * LAMPS + lamp >= lit) {
                    painter.draw(GridClient.SEGMENT, cell, front, up, 0.16f, 0.2f, 0.18f, light,
                            Sheets.cutoutBlockSheet());
                } else if (charge <= 20) {
                    painter.draw(GridClient.SEGMENT, cell, front, up, 1f, 0.3f, 0.2f, FULL_BRIGHT,
                            Sheets.cutoutBlockSheet());
                } else {
                    painter.draw(GridClient.SEGMENT, cell, front, up, 0.35f, 1f, 0.45f, FULL_BRIGHT,
                            Sheets.cutoutBlockSheet());
                }
            }
        }
    }

    @Override
    public AABB getRenderBoundingBox(BlockEntity entity) {
        return new AABB(entity.getBlockPos()).inflate(1).expandTowards(0, PowerSubstationMachine.MAX_BATTERY_LAYERS + 3, 0);
    }
}
