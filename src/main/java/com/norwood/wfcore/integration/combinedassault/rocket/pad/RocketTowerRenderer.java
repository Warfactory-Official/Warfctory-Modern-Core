package com.norwood.wfcore.integration.combinedassault.rocket.pad;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;

import org.joml.Matrix4f;

/** Access arm and platforms on their fixed posts and brackets. Layout frame of {@link PadLayout#TOWER}. */
public class RocketTowerRenderer implements BlockEntityRenderer<RocketTowerMachine> {

    private static final PartModel ARM = new PartModel("tower_access_arm", "arm"), POST = new PartModel("tower_access_arm", "post");
    private static final PartModel PLATFORM = new PartModel("tower_platform", "platform"),
            BRACKET = new PartModel("tower_platform", "bracket");
    private static final float ARM_X = 3.6F, ARM_Y = 36, ARM_Z = -7.3F, PLATFORM_X = 2.5F, PLATFORM_Z = -7.1F;
    private static final int[] PLATFORMS = {20, 28};
    /** Degrees parked. */
    private static final float SWUNG = 90;

    public RocketTowerRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(RocketTowerMachine tower, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!tower.isFormed()) {
            return;
        }
        float away = SWUNG * (1 - tower.travel(partialTick)) * Mth.DEG_TO_RAD;
        pose.pushPose();
        RocketPadRenderer.toLayout(pose, PadLayout.TOWER, tower.getFrontFacing());
        Matrix4f frame = pose.last().pose();
        int lit = lit(tower, Mth.floor(ARM_Y) + 1);
        POST.draw(new Matrix4f(frame).translate(ARM_X, ARM_Y, ARM_Z), lit);
        ARM.draw(new Matrix4f(frame).translate(ARM_X, ARM_Y, ARM_Z).rotateY(away), lit);
        for (int y : PLATFORMS) {
            lit = lit(tower, y + 1);
            BRACKET.draw(new Matrix4f(frame).translate(PLATFORM_X, y, PLATFORM_Z), lit);
            PLATFORM.draw(new Matrix4f(frame).translate(PLATFORM_X, y, PLATFORM_Z).rotateX(away), lit);
        }
        pose.popPose();
    }

    /** Beside the tower's face, open to the sky. */
    private static int lit(RocketTowerMachine tower, int y) {
        return LevelRenderer.getLightColor(tower.getLevel(), tower.world(new BlockPos(2, y, -6)));
    }

    @Override
    public boolean shouldRenderOffScreen(RocketTowerMachine tower) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return RocketPadRenderer.VIEW_DISTANCE;
    }

    @Override
    public AABB getRenderBoundingBox(RocketTowerMachine tower) {
        return tower.bounds();
    }
}
