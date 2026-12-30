package com.norwood.wfcore.power.heat.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.power.heat.HeatMachine;
import org.joml.Matrix4f;

/** Puts a 3x3 model on the footprint, turned to the controller's face. */
public abstract class HeatRenderer<T extends HeatMachine> implements BlockEntityRenderer<T> {

    protected static final int FULL_BRIGHT = 0xF000F0;

    /** Lets hatch and controller faces lie over the model's walls. */
    private static final float INSET = 0.995F;

    private final float turn;

    /** @param turn extra yaw of the source model, degrees */
    protected HeatRenderer(float turn) {
        this.turn = turn;
    }

    protected abstract void draw(T machine, Matrix4f origin, int light, float partialTick);

    @Override
    public void render(T machine, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        if (!machine.isFormed()) return;
        BlockPos base = machine.base();
        BlockPos from = machine.getBlockPos();
        pose.pushPose();
        pose.translate(base.getX() - from.getX() + 0.5, base.getY() - from.getY(), base.getZ() - from.getZ() + 0.5);
        Matrix4f origin = new Matrix4f(pose.last().pose())
                .rotateY((float) Math.toRadians(turn - machine.getFrontFacing().toYRot()))
                .scale(INSET, 1, INSET);
        draw(machine, origin, LevelRenderer.getLightColor(machine.getLevel(), machine.cell(1, 0, -1)), partialTick);
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(T machine) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(T machine) {
        return machine.structureBounds().inflate(1);
    }
}
