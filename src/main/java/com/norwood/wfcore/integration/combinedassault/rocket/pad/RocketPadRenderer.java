package com.norwood.wfcore.integration.combinedassault.rocket.pad;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Arms, counterweights, ring and umbilical masts. Layout frame of {@link PadLayout#PAD}. */
public class RocketPadRenderer implements BlockEntityRenderer<RocketPadMachine> {

    static final int VIEW_DISTANCE = 256;
    private static final float ARM = -48, BOOM_FAN = 13.374F, BOOM = -47.719F, MAST = -79.209F;
    /** Share of the opening the disconnect takes before the mast moves, and how far it pulls back. */
    private static final float PULL = 0.2F, PULL_LENGTH = 0.45F;
    private static final float SLIDE_X = 0.9219F, SLIDE_Y = -0.3874F;
    /** Umbilical masts off the axis, both ways. */
    private static final float MAST_AT = 4.9992F;

    private enum Motion {
        NONE, ARM, BOOM_NORTH, BOOM_SOUTH, BOOM_WEIGHT, MAST, DISCONNECT
    }

    private record Part(PartModel model, float x, float y, float z, float yaw, Motion motion) {}

    private static final List<Part> PARTS = parts();

    public RocketPadRenderer(BlockEntityRendererProvider.Context context) {}

    private static List<Part> parts() {
        PartModel arm = new PartModel("pad_arm", "arm"), weight = new PartModel("pad_arm", "counterweight"),
                housing = new PartModel("pad_arm", "housing");
        PartModel boomNorth = new PartModel("pad_arm_split", "boom_north"), boomSouth = new PartModel("pad_arm_split", "boom_south");
        PartModel weightNorth = new PartModel("pad_arm_split", "counterweight_north"),
                weightSouth = new PartModel("pad_arm_split", "counterweight_south");
        PartModel splitHousing = new PartModel("pad_arm_split", "housing"), ring = new PartModel("pad_ring", "ring");
        List<Part> out = new ArrayList<>();
        float[][] arms = {{8.6F, 0, 0}, {0, -8.6F, 90}, {0, 8.6F, -90}};
        for (float[] at : arms) {
            out.add(new Part(arm, at[0], 0.9F, at[1], at[2], Motion.ARM));
            out.add(new Part(weight, at[0], 0.9F, at[1], at[2], Motion.ARM));
            out.add(new Part(housing, at[0], 0, at[1], at[2], Motion.NONE));
        }
        out.add(new Part(boomNorth, -8.6F, 0.9F, -5, 180, Motion.BOOM_NORTH));
        out.add(new Part(boomSouth, -8.6F, 0.9F, 5, 180, Motion.BOOM_SOUTH));
        out.add(new Part(weightNorth, -8.6F, 0.9F, -5, 180, Motion.BOOM_WEIGHT));
        out.add(new Part(weightSouth, -8.6F, 0.9F, 5, 180, Motion.BOOM_WEIGHT));
        out.add(new Part(splitHousing, -8.6F, 0, 0, 180, Motion.NONE));
        out.add(new Part(ring, 0, 0, 0, 0, Motion.NONE));
        umbilical(out, "pad_fuel_mast", MAST_AT, -45);
        umbilical(out, "pad_lox_mast", -MAST_AT, 45);
        return List.copyOf(out);
    }

    private static void umbilical(List<Part> out, String model, float z, float yaw) {
        out.add(new Part(new PartModel(model, "mast"), MAST_AT, 1.5F, z, yaw, Motion.MAST));
        out.add(new Part(new PartModel(model, "disconnect"), MAST_AT, 1.5F, z, yaw, Motion.DISCONNECT));
        out.add(new Part(new PartModel(model, "base"), MAST_AT, 1.5F, z, yaw, Motion.NONE));
    }

    /** {@code open}: 0 = shut on the rocket, 1 = clear of it. */
    private static void move(Matrix4f at, Motion motion, float open) {
        float mast = MAST * Mth.clamp((open - PULL) / (1 - PULL), 0, 1) * Mth.DEG_TO_RAD;
        switch (motion) {
            case NONE -> {}
            case ARM -> at.rotateZ(ARM * open * Mth.DEG_TO_RAD);
            case BOOM_NORTH -> at.rotateZ(BOOM * open * Mth.DEG_TO_RAD).rotateX(BOOM_FAN * open * Mth.DEG_TO_RAD);
            case BOOM_SOUTH -> at.rotateZ(BOOM * open * Mth.DEG_TO_RAD).rotateX(-BOOM_FAN * open * Mth.DEG_TO_RAD);
            case BOOM_WEIGHT -> at.rotateZ(BOOM * open * Mth.DEG_TO_RAD);
            case MAST -> at.rotateZ(mast);
            case DISCONNECT -> {
                float pull = PULL_LENGTH * Mth.clamp(open / PULL, 0, 1);
                at.rotateZ(mast).translate(SLIDE_X * pull, SLIDE_Y * pull, 0);
            }
        }
    }

    /** Pose at the controller block's corner into the layout frame. */
    static void toLayout(PoseStack pose, PadLayout layout, Direction front) {
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-90F * PadLayout.turn(front).ordinal()));
        pose.translate(-layout.controller.getX(), -layout.controller.getY(), -layout.controller.getZ());
    }

    @Override
    public void render(RocketPadMachine pad, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!pad.isFormed()) {
            return;
        }
        float open = 1 - pad.pad().arms(partialTick);
        pose.pushPose();
        toLayout(pose, PadLayout.PAD, pad.getFrontFacing());
        for (Part part : PARTS) {
            // open air over the deck: the pivot's own cell is inside the housing
            BlockPos lit = pad.world(new BlockPos(Math.round(part.x), 3, Math.round(part.z)));
            Matrix4f at = new Matrix4f(pose.last().pose()).translate(part.x, part.y, part.z).rotateY(part.yaw * Mth.DEG_TO_RAD);
            move(at, part.motion, open);
            part.model.draw(at, LevelRenderer.getLightColor(pad.getLevel(), lit));
        }
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(RocketPadMachine pad) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    @Override
    public AABB getRenderBoundingBox(RocketPadMachine pad) {
        return pad.bounds();
    }
}
