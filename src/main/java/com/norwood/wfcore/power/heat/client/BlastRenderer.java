package com.norwood.wfcore.power.heat.client;

import com.gregtechceu.gtceu.common.data.GTBlocks;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.power.heat.LargeBlastFurnaceMachine;

/** Draws a {@link BlastMesh} over every stack of a formed furnace. */
public class BlastRenderer implements BlockEntityRenderer<LargeBlastFurnaceMachine> {

    private static final int STACKS = 3;
    /** By front, then side stack or middle. */
    private static final BlastMesh[][] MESHES = new BlastMesh[4][2];

    public BlastRenderer(BlockEntityRendererProvider.Context context) {}

    private static BlastMesh mesh(Direction front, boolean middle, ShellMesh.Sprites sprites) {
        // Sides count north, west, south, east
        int side = switch (front) {
            case WEST -> 2;
            case SOUTH -> 4;
            case EAST -> 6;
            default -> 0;
        };
        int size = middle ? 1 : 0;
        BlastMesh mesh = MESHES[side / 2][size];
        if (mesh == null || !mesh.sprites.equals(sprites)) {
            mesh = MESHES[side / 2][size] = middle ? new BlastMesh(7, 4, side, sprites) : new BlastMesh(5, 3, side, sprites);
        }
        return mesh;
    }

    @Override
    public void render(LargeBlastFurnaceMachine machine, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!machine.isFormed()) return;
        ShellMesh.Sprites sprites = AlloyerRenderer.sprites();
        BlockPos from = machine.getBlockPos();
        for (int stack = 0; stack < STACKS; stack++) {
            if (!machine.has(stack)) continue;
            BlastMesh mesh = mesh(machine.getFrontFacing(), stack == 1, sprites);
            BlockPos middle = machine.base(stack);
            float hot = machine.needles.at(LargeBlastFurnaceMachine.GLOW + stack, partialTick);
            float flicker = hot * (0.88F + 0.12F * (float) Math.sin((machine.getLevel().getGameTime() % 10_000 + partialTick) * 0.35F + 2 * stack));
            pose.pushPose();
            pose.translate(middle.getX() - from.getX() + 0.5, 0, middle.getZ() - from.getZ() + 0.5);
            ShellPainter.draw(mesh, mesh.whole, machine.getLevel(), middle, GTBlocks.CASING_PRIMITIVE_BRICKS.get(), rise -> flicker * mesh.reach(rise), flicker, pose, buffers);
            pose.popPose();
        }
    }

    @Override
    public boolean shouldRenderOffScreen(LargeBlastFurnaceMachine machine) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(LargeBlastFurnaceMachine machine) {
        return AABB.encapsulatingFullBlocks(machine.base(0), machine.base(2).above(7)).inflate(2, 0, 2);
    }
}
