package com.norwood.wfcore.power.gas_turbine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.power.gas_turbine.GasTurbineBoilerMachine;
import org.joml.Matrix4f;

/** Duct with a window onto the tubes on each side, steam drum and stack. */
public class RecoveryBoilerRenderer implements BlockEntityRenderer<GasTurbineBoilerMachine> {

    private static final MeshKit KIT = new MeshKit(WFCore.id("model/reactor/recovery_boiler_kit.glb"));
    private static final int WHITE = 0xFFFFFFFF, COLD = 0xFF9A7A66, HOT = 0xFFFF8A3C;

    public RecoveryBoilerRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(GasTurbineBoilerMachine boiler, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        MeshKit.Parts kit = KIT.parts();
        if (!boiler.isFormed() || kit == null) return;
        BlockPos at = boiler.cell(1, 0, 0).subtract(boiler.getBlockPos());
        Matrix4f base = new Matrix4f(pose.last().pose()).translate(at.getX() + 0.5F, at.getY(), at.getZ() + 0.5F)
                .rotateY(-(boiler.getFrontFacing().toYRot() + 180) * Mth.DEG_TO_RAD).translate(0, 0, -0.5F);
        int lit = LevelRenderer.getLightColor(boiler.getLevel(), boiler.cell(1, 4, 1));
        float glow = boiler.needles.at(0, partialTick);
        kit.draw(kit.part("shell"), base, lit, WHITE);
        kit.draw(kit.part("tubes"), base, LightTexture.pack(Math.max(LightTexture.block(lit), Math.round(15 * glow)), LightTexture.sky(lit)), FastColor.ARGB32.lerp(glow, COLD, HOT));
        kit.pane("glass", base, lit);
    }

    @Override
    public AABB getRenderBoundingBox(GasTurbineBoilerMachine boiler) {
        return boiler.structureBounds();
    }

    @Override
    public boolean shouldRenderOffScreen(GasTurbineBoilerMachine boiler) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
