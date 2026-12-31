package com.norwood.wfcore.glyphid.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.glyphid.FarmMachine;
import com.wf.wflib.colony.api.GlyphidEggs;
import org.joml.Matrix4f;

/** Joints: {@code glyphid_farm/kit.py}. */
class FarmRenderer implements BlockEntityRenderer<FarmMachine> {

    private static final int WHITE = 0xFFFFFFFF, WARNING = 80;
    private static final float HEART_Y = 4.2F, HEART_Z = 0.4F, JAW_Y = 4.05F, JAW_Z = -1.775F, HIP_Y = 3.225F, HIP_Z = -0.785F, BELT_Y = 1.52F, TIP_Y = 3F, BELT_FROM = 5F, BELT_TO = 6.3F, FALL = 0.12F;

    @Override
    public void render(FarmMachine farm, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        MeshKit.Parts kit = GlyphidClient.FARM.parts();
        if (!farm.isFormed() || kit == null) return;
        BlockPos foot = farm.foot(), from = foot.subtract(farm.getBlockPos());
        int lit = LevelRenderer.getLightColor(farm.getLevel(), foot.above(4));
        pose.pushPose();
        pose.translate(from.getX() + 0.5, from.getY(), from.getZ() + 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - farm.getFrontFacing().toYRot()));
        Matrix4f base = pose.last().pose();
        kit.draw(kit.part("still"), base, lit, WHITE);
        boolean raging = farm.readout(FarmMachine.STRAIN) >= WARNING, flash = raging && farm.getLevel().getGameTime() % 20 < 10;
        kit.draw(kit.part("beacon"), base, flash ? LightTexture.FULL_BRIGHT : lit, flash ? WHITE : 0xFF6A5450);
        boolean powered = farm.isWorkingEnabled() && farm.readout(FarmMachine.STATE) != FarmMachine.NO_POWER;
        kit.draw(kit.part("lamp"), base, powered ? LightTexture.FULL_BRIGHT : lit, powered ? WHITE : 0xFF7A6A50);
        if (farm.hasQueen()) queen(farm, kit, base, lit, partialTick);
        float way = farm.belt(partialTick);
        if (way < 1 && farm.caste() != null) {
            kit.draw(kit.part("egg"), new Matrix4f(base).translate(0, Mth.lerp(Mth.square(Math.min(1, way / FALL)), TIP_Y, BELT_Y), Mth.lerp(Math.max(0, way - FALL) / (1 - FALL), BELT_FROM, BELT_TO)), lit, 0xFF000000 | GlyphidEggs.color(farm.caste(), false));
        }
        pose.popPose();
    }

    private static void queen(FarmMachine farm, MeshKit.Parts kit, Matrix4f base, int light, float partialTick) {
        float time = farm.getLevel().getGameTime() % 24_000 + partialTick, wild = farm.needles.at(FarmMachine.STRAIN_DIAL, partialTick);
        float size = 0.25F + 0.75F * farm.needles.at(FarmMachine.SIZE, partialTick);
        float shake = wild * wild * 0.09F, pace = 1 + 2 * wild;
        Matrix4f body = new Matrix4f(base).translate(shake * Mth.sin(time * 1.9F), shake * Mth.sin(time * 2.7F), 0)
                .translate(0, HEART_Y * (1 - size), 0).scale(size);
        kit.draw(kit.part("queen"), body, light, WHITE);
        float breath = Mth.sin(time * 0.07F * pace), chew = 0.12F + 0.1F * Mth.sin(time * 0.11F * pace) + 0.25F * wild;
        kit.draw(kit.part("jaw_top"), new Matrix4f(body).translate(0, JAW_Y, JAW_Z).rotateX(chew).translate(0, -JAW_Y, -JAW_Z), light, WHITE);
        kit.draw(kit.part("jaw_left"), new Matrix4f(body).translate(0, JAW_Y, JAW_Z).rotateY(-chew).translate(0, -JAW_Y, -JAW_Z), light, WHITE);
        kit.draw(kit.part("jaw_right"), new Matrix4f(body).translate(0, JAW_Y, JAW_Z).rotateY(chew).translate(0, -JAW_Y, -JAW_Z), light, WHITE);
        for (int side = -1; side <= 1; side += 2) {
            for (int leg = 0; leg < 3; leg++) {
                float kick = (0.05F + 0.3F * wild) * Mth.sin(time * 0.13F * pace + leg * 2.1F + side);
                kit.draw(kit.part("leg" + (side < 0 ? "r" : "l") + leg), new Matrix4f(body).translate(0, HIP_Y, HIP_Z).rotateZ(kick).translate(0, -HIP_Y, -HIP_Z), light, WHITE);
            }
        }
        float swell = 1 + 0.025F * breath + 0.06F * farm.readout(FarmMachine.EGG) / 100F;
        int glow = LightTexture.pack(Math.max(LightTexture.block(light), 9), LightTexture.sky(light));
        kit.draw(kit.part("sac"), new Matrix4f(body).translate(0, HEART_Y, HEART_Z).scale(swell, swell, 1 + 0.02F * breath).translate(0, -HEART_Y, -HEART_Z), glow, WHITE);
    }

    @Override
    public boolean shouldRenderOffScreen(FarmMachine farm) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(FarmMachine farm) {
        return farm.structureBounds().inflate(2);
    }
}
