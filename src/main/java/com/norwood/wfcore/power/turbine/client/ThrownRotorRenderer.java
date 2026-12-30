package com.norwood.wfcore.power.turbine.client;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.norwood.wfcore.power.turbine.ThrownRotorEntity;

public class ThrownRotorRenderer extends EntityRenderer<ThrownRotorEntity> {

    /** Of the rotor in its item model. */
    private static final float DIAMETER = 15 / 16F;

    private final ItemRenderer items;

    public ThrownRotorRenderer(EntityRendererProvider.Context context) {
        super(context);
        items = context.getItemRenderer();
    }

    @Override
    public void render(ThrownRotorEntity thrown, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float height = thrown.getBbHeight(), lay = thrown.lay(partialTick), scale = height / DIAMETER;
        pose.pushPose();
        pose.translate(0, Mth.lerp(lay, height / 2, height * 0.16F), 0);
        pose.mulPose(Axis.YP.rotationDegrees(-thrown.getYRot()));
        pose.mulPose(Axis.ZP.rotation(lay * Mth.HALF_PI));
        pose.mulPose(Axis.YP.rotation(Mth.HALF_PI));
        pose.mulPose(Axis.ZP.rotation(-thrown.roll(partialTick)));
        pose.scale(scale, scale, scale);
        items.renderStatic(thrown.rotor(), ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers, thrown.level(), thrown.getId());
        pose.popPose();
        super.render(thrown, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(ThrownRotorEntity thrown) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
