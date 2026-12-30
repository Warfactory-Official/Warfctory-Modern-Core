package com.norwood.wfcore.reactor.rbmk.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

import com.norwood.wfcore.reactor.client.RodModels;
import com.norwood.wfcore.reactor.rbmk.RbmkMachine;
import com.norwood.wfcore.reactor.rbmk.RbmkSim;
import org.joml.Matrix4f;

/** Core and wall as one mesh; on top of it the drives of the control rods, the lids, the rods in open channels and the Cherenkov glow. */
public class RbmkRenderer implements BlockEntityRenderer<RbmkMachine> {

    private static final String[] HEADS = { "head_0", "head_1", "head_2", "head_3", "head_4" };
    private static final int GLOW_FLUX = 5;
    /** Beyond this the rods in their channels are not drawn. */
    private static final int RODS_SEEN = 48;
    /** Way of a drive, how far rods look out of their channel, blocks. */
    private static final float DRIVE = 0.8F, HEAD = 0.12F;
    /** Hinge line of a lid in its column, blocks; swing in radians. */
    private static final float HINGE_Y = 4.23F, HINGE_Z = 0.45F, SWING = 95 * Mth.DEG_TO_RAD;
    private static final float THICK = 1.25F, PRESSED = 0.05F;

    public RbmkRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(RbmkMachine machine, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        if (!machine.isFormed()) return;
        BlockPos first = machine.column(0, 0).subtract(machine.getBlockPos());
        Matrix4f core = new Matrix4f(pose.last().pose()).translate(first.getX() + 0.5F, first.getY(), first.getZ() + 0.5F)
                .rotateY((180 - machine.getFrontFacing().toYRot()) * Mth.DEG_TO_RAD);
        int sky = LevelRenderer.getLightColor(machine.getLevel(), BlockPos.containing(machine.rodCentre()));
        RbmkModel.draw(machine, core, sky);
        Matrix4f panel = new Matrix4f(core).translate(-machine.shape().side(), 0, -machine.shape().back());
        RbmkModel.part("az5_case", panel, sky);
        RbmkModel.part("az5", panel.translate(0, 0, PRESSED * machine.getButton(partialTick)), sky);
        boolean near = machine.rodCentre().closerThan(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), RODS_SEEN);
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            int type = machine.shape().type(i % RbmkSim.WIDTH, i / RbmkSim.WIDTH);
            if (type != RbmkSim.CONTROL && type != RbmkSim.AUTO && type != RbmkSim.FUEL) continue;
            Matrix4f at = new Matrix4f(core).translate(i % RbmkSim.WIDTH, 0, i / RbmkSim.WIDTH);
            if (type != RbmkSim.FUEL) {
                RbmkModel.part(type == RbmkSim.AUTO ? "head_auto" : HEADS[machine.group(i)], at.translate(0, DRIVE * machine.level(i), 0), sky);
                continue;
            }
            float lid = machine.getLid(i, partialTick);
            RbmkModel.part("lid", new Matrix4f(at).translate(0, HINGE_Y, HINGE_Z).rotateX((float) (SWING * Mth.smoothstep(lid))).translate(0, -HINGE_Y, -HINGE_Z), sky);
            if (lid == 0) continue;
            Item rod = machine.shownRod(i);
            if (near && rod != Items.AIR) {
                RodModels.draw(rod, new Matrix4f(at).translate(0, RbmkMachine.HEIGHT + HEAD, 0).scale(THICK, 1, THICK), RbmkMachine.HEIGHT, sky, buffers);
            }
            if (machine.flux(i) > GLOW_FLUX) cherenkov(buffers.getBuffer(RenderType.lightning()), at);
        }
    }

    private static void cherenkov(VertexConsumer out, Matrix4f at) {
        for (float y = 0.75F; y <= 3.75F; y += 0.25F) {
            slab(out, at, y, 0.31F, -0.13F, 0.13F);
            slab(out, at, y, 0.13F, 0.13F, 0.31F);
            slab(out, at, y, 0.13F, -0.31F, -0.13F);
        }
    }

    /** Part of an octagon: {@code wide} at the end nearer its middle. */
    private static void slab(VertexConsumer out, Matrix4f at, float y, float wide, float from, float to) {
        float low = to > 0.2F ? 0.31F : wide, high = from < -0.2F ? 0.31F : wide;
        out.addVertex(at, -low, y, from).setColor(0.4F, 0.9F, 1, 0.1F);
        out.addVertex(at, -high, y, to).setColor(0.4F, 0.9F, 1, 0.1F);
        out.addVertex(at, high, y, to).setColor(0.4F, 0.9F, 1, 0.1F);
        out.addVertex(at, low, y, from).setColor(0.4F, 0.9F, 1, 0.1F);
    }

    @Override
    public AABB getRenderBoundingBox(RbmkMachine machine) {
        return machine.structureBounds().expandTowards(0, 2, 0);
    }

    @Override
    public boolean shouldRenderOffScreen(RbmkMachine machine) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
