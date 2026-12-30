package com.norwood.wfcore.power.grid.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.client.model.data.ModelData;

import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.client.renderer.BlockEntityWithBERModelRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * Small models on a formed multiblock's casings, after GregTech's own renderer. An accent shows only while the block
 * carrying it is the plain casing and the cell it stands in is free, so hatches, covers and wires stay in the open.
 */
abstract class AccentRenderer implements BlockEntityRenderer<BlockEntity> {

    static final int FULL_BRIGHT = 0xF000F0;

    private final BlockEntityWithBERModelRenderer<BlockEntity> machine;

    AccentRenderer(BlockEntityRendererProvider.Context context) {
        machine = new BlockEntityWithBERModelRenderer<>(context);
    }

    @Override
    public void render(BlockEntity entity, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        machine.render(entity, partialTick, pose, buffers, light, overlay);
        if (entity instanceof MultiblockControllerMachine controller && controller.isFormed()) {
            accents(controller, partialTick, new Painter(entity.getLevel(), entity.getBlockPos(), pose, buffers));
        }
    }

    abstract void accents(MultiblockControllerMachine controller, float partialTick, Painter painter);

    @Override
    public boolean shouldRenderOffScreen(BlockEntity entity) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    /** Draws models at world cells, relative to the controller. */
    static final class Painter {

        private final Level level;
        private final BlockPos origin;
        private final PoseStack pose;
        private final MultiBufferSource buffers;

        private Painter(Level level, BlockPos origin, PoseStack pose, MultiBufferSource buffers) {
            this.level = level;
            this.origin = origin;
            this.pose = pose;
            this.buffers = buffers;
        }

        Level level() {
            return level;
        }

        boolean is(BlockPos pos, Block block) {
            return level.getBlockState(pos).is(block);
        }

        boolean free(BlockPos pos) {
            return level.getBlockState(pos).isAir();
        }

        long time() {
            return level.getGameTime();
        }

        /** The model, authored for the north side, in {@code cell} turned to {@code side}. */
        void draw(ModelResourceLocation model, BlockPos cell, Direction side) {
            draw(model, cell, side, 0, 1, 1, 1, LevelRenderer.getLightColor(level, cell), Sheets.cutoutBlockSheet());
        }

        /** As {@link #draw}, lifted by {@code up}; the colour reaches the faces with a tint index. */
        void draw(ModelResourceLocation model, BlockPos cell, Direction side, float up, float r, float g, float b,
                  int light, RenderType type) {
            pose.pushPose();
            pose.translate(cell.getX() - origin.getX() + 0.5, cell.getY() - origin.getY() + up,
                    cell.getZ() - origin.getZ() + 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(180 - side.toYRot()));
            pose.translate(-0.5, 0, -0.5);
            Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(),
                    buffers.getBuffer(type), null, Minecraft.getInstance().getModelManager().getModel(model), r, g, b,
                    light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, type);
            pose.popPose();
        }

        /** On the {@code side} face of the casing at {@code at}. */
        void onFace(ModelResourceLocation model, BlockPos at, Direction side, Block casing) {
            BlockPos out = at.relative(side);
            if (is(at, casing) && free(out)) draw(model, at, side, 0, 1, 1, 1, LevelRenderer.getLightColor(level, out),
                    Sheets.cutoutBlockSheet());
        }

        /** On top of the casing at {@code at}. */
        void onTop(ModelResourceLocation model, BlockPos at, Direction side, Block casing) {
            if (is(at, casing) && free(at.above())) draw(model, at.above(), side);
        }
    }
}
