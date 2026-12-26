package com.norwood.wfcore.rack.client;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.norwood.wfcore.rack.RackShelfEntity;

public class RackShelfRenderer extends EntityRenderer<RackShelfEntity> {

    public RackShelfRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(RackShelfEntity shelf, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(0, shelf.getBbHeight() / 2, 0);
        pose.mulPose(Axis.YP.rotationDegrees(180 - shelf.getYRot()));
        pose.mulPose(Axis.XP.rotationDegrees(-shelf.pitch(partialTick)));
        ServerRackRenderer.drawLoose(shelf, pose.last().pose(), light);
        pose.popPose();
        super.render(shelf, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(RackShelfEntity shelf) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
