package com.norwood.wfcore.reactor.watz.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.reactor.client.ReactorModels;
import com.norwood.wfcore.reactor.watz.WatzMachine;
import org.joml.Matrix4f;

public class WatzRenderer implements BlockEntityRenderer<WatzMachine> {

    private static final MachineModel SEGMENT = new MachineModel(WFCore.id("model/reactor/watz_segment.glb"));
    private static final float GLOW_FLUX = 1_000_000, PRESSED = 0.08F;

    public WatzRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(WatzMachine watz, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        if (!watz.isFormed()) return;
        BlockPos at = watz.centre().subtract(watz.getBlockPos());
        Matrix4f model = new Matrix4f(pose.last().pose()).translate(at.getX() + 0.5F, at.getY(), at.getZ() + 0.5F)
                .rotateY((180 - watz.getFrontFacing().toYRot()) * Mth.DEG_TO_RAD);
        int lit = LevelRenderer.getLightColor(watz.getLevel(), watz.cell(WatzMachine.MID, 1, -1));
        float power = Mth.clamp((float) (Math.log1p(watz.readout(WatzMachine.FLUX)) / Math.log1p(GLOW_FLUX)), 0, 1);
        boolean covered = watz.readout(WatzMachine.PLACE) < watz.readout(WatzMachine.TOTAL);
        float pressed = PRESSED * watz.getButton(partialTick);
        ReactorModels.draw(SEGMENT, model, lit, 0xFFFFFFFF, (name, node) -> {
            if (name.equals("glow") || name.equals("seam") && !covered) ReactorModels.hide(node);
            else if (name.equals("scram")) node.translate(0, 0, pressed);
        });
        double time = watz.getLevel().getGameTime() + partialTick;
        ReactorModels.draw(SEGMENT, model, power > 0 ? LightTexture.FULL_BRIGHT : lit,
                glow(power, time, watz.readout(WatzMachine.PLACE)), (name, node) -> {
                    if (!name.equals("glow")) ReactorModels.hide(node);
                });
    }

    /** Green-blue shimmer that travels down the stack. */
    private static int glow(float power, double time, int place) {
        float wave = 0.85F + 0.15F * Mth.sin((float) (time * 0.15 + place * 1.6));
        float lit = power == 0 ? 0 : (0.35F + 0.65F * power) * wave;
        return FastColor.ARGB32.color(255, (int) Mth.lerp(lit, 70, 80), (int) Mth.lerp(lit, 78, 255), (int) Mth.lerp(lit, 84, 220));
    }

    @Override
    public boolean shouldRenderOffScreen(WatzMachine watz) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(WatzMachine watz) {
        return watz.structureBounds().inflate(0.1);
    }
}
