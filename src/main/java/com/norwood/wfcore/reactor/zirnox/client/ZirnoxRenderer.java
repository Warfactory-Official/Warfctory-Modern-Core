package com.norwood.wfcore.reactor.zirnox.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.reactor.RodHost;
import com.norwood.wfcore.reactor.client.ReactorModels;
import com.norwood.wfcore.reactor.client.RodModels;
import com.norwood.wfcore.reactor.crane.Gantry;
import com.norwood.wfcore.reactor.zirnox.ZirnoxMachine;
import org.joml.Matrix4f;

/** The vessel shudders near bursting; the cage stands still. */
public class ZirnoxRenderer implements BlockEntityRenderer<ZirnoxMachine> {

    private static final MachineModel VESSEL = new MachineModel(WFCore.id("model/reactor/zirnox_core.glb"));

    /** Beyond this the rods in the roof are not drawn. */
    private static final int RODS_SEEN = 48;
    /** How far they look out, blocks. */
    private static final float HEAD = 0.2F;

    public ZirnoxRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(ZirnoxMachine machine, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        if (!machine.isFormed()) return;
        BlockPos at = machine.cell(6, 1, 6).subtract(machine.getBlockPos());
        Matrix4f model = new Matrix4f(pose.last().pose()).translate(at.getX() + 0.5F, at.getY(), at.getZ() + 0.5F)
                .rotateY((270 - machine.getFrontFacing().toYRot()) * Mth.DEG_TO_RAD);
        int lit = LevelRenderer.getLightColor(machine.getLevel(), machine.cell(6, 15, 6));
        float time = machine.getLevel().getGameTime() + partialTick;
        float wheel = machine.getWheel(partialTick);
        float shake = (float) Math.max(0, machine.getStress() - 0.9) * 0.6F;
        float cover = machine.getCover(partialTick), slid = (float) (ZirnoxMachine.COVER_WAY * Mth.smoothstep(cover));
        float pressed = machine.getButton(partialTick) * 0.09F;
        ReactorModels.draw(VESSEL, model, lit, 0xFFFFFFFF, (name, node) -> {
            if (name.equals("frame") || name.equals("cover_rails")) return;
            if (name.startsWith("cover")) {
                node.translate(0, 0, name.equals("cover_a") ? slid : -slid);
                return;
            }
            node.translate(Mth.sin(time * 2.9F) * shake, 0, Mth.cos(time * 3.7F) * shake);
            if (name.equals("scram")) node.translate(-pressed, 0, 0);
            if (name.equals("valve")) node.translate(0, 4, 0).rotateZ(wheel).translate(0, -4, 0);
        });
        if (cover == 0 || !machine.rodCentre().closerThan(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), RODS_SEEN)) return;
        Vec3 origin = Vec3.atLowerCornerOf(machine.getBlockPos());
        for (RodHost.Channel channel : machine.rodChannels()) {
            Item rod = machine.shownRod(channel.slot());
            if (rod == Items.AIR) continue;
            Vec3 top = channel.top().subtract(origin);
            RodModels.draw(rod, new Matrix4f(pose.last().pose()).translate((float) top.x, (float) top.y + HEAD, (float) top.z).scale(0.9F, 1, 0.9F),
                    Gantry.ROD, lit, buffers);
        }
    }

    @Override
    public AABB getRenderBoundingBox(ZirnoxMachine machine) {
        return machine.structureBounds();
    }

    @Override
    public boolean shouldRenderOffScreen(ZirnoxMachine machine) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
