package com.norwood.wfcore.air.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FastColor;
import net.minecraft.world.phys.AABB;

import com.norwood.wfcore.air.AirCollectorMachine;
import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.power.turbine.RotorRack;
import org.joml.Matrix4f;

import static com.norwood.wfcore.air.AirCollectorMachine.*;

/** Joints: {@code air/kit.py}. */
class AirRenderer implements BlockEntityRenderer<AirCollectorMachine> {

    private static final int WHITE = 0xFFFFFFFF, CLEAN = 0xFFF2EEDC, GRIME = 0xFF6E5638, BARE = 0xFF8A93A0;
    private static final float FAN_X = 3, FAN_Y = 4, FAN_Z = -1, DRAWER_X = 0.74F;

    @Override
    public void render(AirCollectorMachine air, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        MeshKit.Parts kit = AirClient.KIT.parts();
        if (!air.isFormed() || kit == null) return;
        BlockPos foot = air.foot(), from = foot.subtract(air.getBlockPos());
        int front = LevelRenderer.getLightColor(air.getLevel(), foot.above(3).relative(air.getFrontFacing(), 2)), roof = LevelRenderer.getLightColor(air.getLevel(), foot.above(9).relative(air.getFrontFacing(), -2));
        pose.pushPose();
        pose.translate(from.getX() + 0.5, from.getY(), from.getZ() + 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - air.getFrontFacing().toYRot()));
        Matrix4f base = pose.last().pose();
        kit.draw(kit.part("front"), base, front, WHITE);
        kit.draw(kit.part("back"), base, roof, WHITE);
        kit.draw(kit.part("rime"), base, roof, FastColor.ARGB32.lerp(air.needles.at(COLD_DIAL, partialTick), BARE, WHITE));
        float angle = air.angle(partialTick);
        for (int fan = 0; fan < FANS; fan++) {
            int metal = RotorRack.color(air.rotorData(), fan);
            if (metal != 0) kit.draw(kit.part("fan"), new Matrix4f(base).translate((fan - 1) * FAN_X, FAN_Y, FAN_Z).rotateZ(angle + fan), front, metal);
            for (int drawer = 0; drawer < DRAWERS; drawer++) {
                int dirt = air.dirt(fan * DRAWERS + drawer);
                if (dirt == NO_FILTER) continue;
                Matrix4f at = new Matrix4f(base).translate((fan - 1) * FAN_X + (drawer - 1.5F) * DRAWER_X, 0, 0);
                kit.draw(kit.part("filter"), at, front, FastColor.ARGB32.lerp(dirt / 100F, CLEAN, GRIME));
                kit.draw(kit.part("handle"), at, front, WHITE);
            }
        }
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(AirCollectorMachine air) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(AirCollectorMachine air) {
        return air.structureBounds().inflate(2);
    }
}
