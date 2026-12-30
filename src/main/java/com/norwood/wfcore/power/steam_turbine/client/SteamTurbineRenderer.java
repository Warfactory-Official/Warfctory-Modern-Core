package com.norwood.wfcore.power.steam_turbine.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.power.steam_turbine.SteamTurbineMachine;
import com.norwood.wfcore.power.steam_turbine.SteamTurbineSize;
import org.joml.Matrix4f;

/** Lower casing and ring frames; the fitted rotors turn between them, inlet to exhaust. */
public class SteamTurbineRenderer implements BlockEntityRenderer<SteamTurbineMachine> {

    private static final MeshKit LARGE = new MeshKit(WFCore.id("model/reactor/steam_turbine_kit.glb")),
            SMALL = new MeshKit(WFCore.id("model/reactor/small_steam_turbine_kit.glb"));
    private static final float FAN = -7.5F;
    private static final int FAN_GEAR = 4, WHITE = 0xFFFFFFFF;

    public SteamTurbineRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SteamTurbineMachine machine, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        SteamTurbineSize size = machine.size();
        MeshKit.Parts kit = (size.lengthwise ? LARGE : SMALL).parts();
        if (!machine.isFormed() || kit == null) return;
        BlockPos at = machine.origin().subtract(machine.getBlockPos());
        float turn = machine.getFrontFacing().toYRot();
        Matrix4f base = new Matrix4f(pose.last().pose()).translate(at.getX() + 0.5F, at.getY(), at.getZ() + 0.5F)
                .rotateY((size.lengthwise ? 270 - turn : 180 - turn) * Mth.DEG_TO_RAD).translate(0, 0, -size.before);
        int lit = LevelRenderer.getLightColor(machine.getLevel(), machine.origin().above(size.slices[0].length));
        float angle = machine.rotorAngle(partialTick);
        kit.draw(kit.part("shell"), base, lit, WHITE);
        kit.pane("glass", base, lit);
        if (size.lengthwise) kit.draw(kit.part("fan"), new Matrix4f(base).translate(0, size.axis, FAN).rotateZ(angle * FAN_GEAR), lit, WHITE);
        kit.draw(kit.part("shaft"), new Matrix4f(base).translate(0, size.axis, 0).rotateZ(angle), lit, WHITE);
        for (int stage = 0; stage < size.stages; stage++) {
            int color = machine.color(stage);
            if (color == 0) continue;
            float along = size.lengthwise ? size.along[stage] : 0;
            kit.draw(kit.part("rotor" + stage), new Matrix4f(base).translate(0, size.axis, along).rotateZ(angle), lit, color);
        }
    }

    @Override
    public AABB getRenderBoundingBox(SteamTurbineMachine machine) {
        return machine.structureBounds();
    }

    @Override
    public boolean shouldRenderOffScreen(SteamTurbineMachine machine) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
