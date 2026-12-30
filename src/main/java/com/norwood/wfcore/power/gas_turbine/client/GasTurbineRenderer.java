package com.norwood.wfcore.power.gas_turbine.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.power.gas_turbine.GasTurbineMachine;
import com.norwood.wfcore.power.gas_turbine.GasTurbineSize;
import org.joml.Matrix4f;

/** One shell with windows; both rotors turn on the shaft in their material's colour, flames stand in the burners. */
public class GasTurbineRenderer implements BlockEntityRenderer<GasTurbineMachine> {

    private static final MeshKit LARGE = new MeshKit(WFCore.id("model/reactor/gas_turbine_kit.glb")),
            SMALL = new MeshKit(WFCore.id("model/reactor/small_gas_turbine_kit.glb"));
    private static final int WHITE = 0xFFFFFFFF;

    public GasTurbineRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(GasTurbineMachine machine, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        GasTurbineSize size = machine.size();
        MeshKit.Parts kit = (size == GasTurbineSize.SMALL ? SMALL : LARGE).parts();
        if (!machine.isFormed() || kit == null) return;
        BlockPos at = machine.cell(size.middle, 0, 0).subtract(machine.getBlockPos());
        Matrix4f base = new Matrix4f(pose.last().pose()).translate(at.getX() + 0.5F, at.getY(), at.getZ() + 0.5F)
                .rotateY(-(machine.getFrontFacing().toYRot() + 180) * Mth.DEG_TO_RAD).translate(0, 0, -0.5F);
        int lit = LevelRenderer.getLightColor(machine.getLevel(), machine.cell(size.middle, size.slices[0].length, size.slices.length / 2 + 1));
        float angle = machine.getAngle(partialTick);
        kit.draw(kit.part("shell"), base, lit, WHITE);
        kit.pane("glass", base, lit);
        if (machine.isBurning()) {
            int green = 130 + (int) (20 * Mth.sin(angle * 5));
            kit.draw(kit.part("fire"), base, LightTexture.FULL_BRIGHT, 0xFFFF0030 | green << 8);
        }
        Matrix4f shaft = new Matrix4f(base).translate(0, size.axis, 0).rotateZ(angle);
        int compressor = machine.color(GasTurbineMachine.COMPRESSOR), turbine = machine.color(GasTurbineMachine.TURBINE);
        if (compressor != 0) kit.draw(kit.part("compressor"), shaft, lit, compressor);
        if (turbine != 0) kit.draw(kit.part("turbine"), shaft, lit, turbine);
    }

    @Override
    public AABB getRenderBoundingBox(GasTurbineMachine machine) {
        return machine.structureBounds();
    }

    @Override
    public boolean shouldRenderOffScreen(GasTurbineMachine machine) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
