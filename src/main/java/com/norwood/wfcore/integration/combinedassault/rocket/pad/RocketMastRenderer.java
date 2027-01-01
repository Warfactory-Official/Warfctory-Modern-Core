package com.norwood.wfcore.integration.combinedassault.rocket.pad;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.mojang.blaze3d.vertex.PoseStack;

import org.joml.Matrix4f;

/** Tip and lamp; the lamp blinks at night. Layout frame of {@link PadLayout#MAST}. */
public class RocketMastRenderer implements BlockEntityRenderer<MultiblockControllerMachine> {

    private static final PartModel TOP = new PartModel("mast_top", "top"), LIT = new PartModel("mast_top", "lit"),
            DARK = new PartModel("mast_top", "dark");
    private static final int TIP = 52;
    /** Ticks on, then as long off. */
    private static final int BLINK = 20;
    private static final int DUSK = 13000, DAWN = 23000, DAY = 24000;

    public RocketMastRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(MultiblockControllerMachine mast, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        if (!mast.isFormed()) {
            return;
        }
        long time = mast.getLevel().getDayTime() % DAY;
        boolean on = time >= DUSK && time < DAWN && mast.getLevel().getGameTime() / BLINK % 2 == 0;
        pose.pushPose();
        RocketPadRenderer.toLayout(pose, PadLayout.MAST, mast.getFrontFacing());
        Matrix4f at = pose.last().pose().translate(0, TIP, 0, new Matrix4f());
        int sky = LevelRenderer.getLightColor(mast.getLevel(),
                PadLayout.MAST.world(mast.getBlockPos(), mast.getFrontFacing(), new BlockPos(0, TIP + 1, 0)));
        TOP.draw(at, sky);
        if (on) {
            LIT.draw(at, LightTexture.FULL_BRIGHT);
        } else {
            DARK.draw(at, sky);
        }
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(MultiblockControllerMachine mast) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return RocketPadRenderer.VIEW_DISTANCE;
    }

    @Override
    public AABB getRenderBoundingBox(MultiblockControllerMachine mast) {
        return PadLayout.MAST.bounds(mast.getBlockPos(), mast.getFrontFacing()).inflate(2);
    }
}
