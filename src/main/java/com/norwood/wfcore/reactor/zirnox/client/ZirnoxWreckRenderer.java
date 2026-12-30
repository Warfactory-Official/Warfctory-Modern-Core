package com.norwood.wfcore.reactor.zirnox.client;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.reactor.client.ReactorModels;
import com.norwood.wfcore.reactor.zirnox.ZirnoxWreckBlock;
import com.norwood.wfcore.reactor.zirnox.ZirnoxWreckEntity;
import org.joml.Matrix4f;

public class ZirnoxWreckRenderer implements BlockEntityRenderer<ZirnoxWreckEntity> {

    private static final MachineModel WRECK = new MachineModel(WFCore.id("model/reactor/zirnox_destroyed.glb"));

    public ZirnoxWreckRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(ZirnoxWreckEntity wreck, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        float yaw = wreck.getBlockState().getValue(ZirnoxWreckBlock.FACING).toYRot();
        Matrix4f model = new Matrix4f(pose.last().pose()).translate(0.5F, 0, 0.5F)
                .rotateY((270 - yaw) * Mth.DEG_TO_RAD);
        ReactorModels.draw(WRECK, model, light, 0xFFFFFFFF, (name, node) -> {});
    }

    @Override
    public AABB getRenderBoundingBox(ZirnoxWreckEntity wreck) {
        return new AABB(wreck.getBlockPos()).inflate(6, 0, 6).expandTowards(0, 13, 0);
    }

    @Override
    public boolean shouldRenderOffScreen(ZirnoxWreckEntity wreck) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
