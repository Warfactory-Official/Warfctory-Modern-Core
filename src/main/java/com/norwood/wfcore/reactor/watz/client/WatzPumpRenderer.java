package com.norwood.wfcore.reactor.watz.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.reactor.client.ReactorModels;
import com.norwood.wfcore.reactor.watz.WatzPumpMachine;
import org.joml.Matrix4f;

public class WatzPumpRenderer implements BlockEntityRenderer<WatzPumpMachine> {

    private static final MachineModel PUMP = new MachineModel(WFCore.id("model/reactor/watz_pump.glb"));

    public WatzPumpRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(WatzPumpMachine pump, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        if (!pump.isFormed()) return;
        ReactorModels.draw(PUMP, new Matrix4f(pose.last().pose()).translate(0.5F, 0, 0.5F),
                LevelRenderer.getLightColor(pump.getLevel(), pump.getBlockPos().above(2)), 0xFFFFFFFF, (name, node) -> {});
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(WatzPumpMachine pump) {
        return pump.structureBounds().inflate(1, 0, 1);
    }
}
