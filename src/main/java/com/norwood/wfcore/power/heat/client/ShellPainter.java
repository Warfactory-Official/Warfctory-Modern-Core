package com.norwood.wfcore.power.heat.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.ArrayList;
import java.util.List;

/** Draws a {@link ShellMesh} and its heat over that. */
final class ShellPainter {

    interface Heat {

        /** 0 to 1 at a height, given as a share of the vessel's. */
        float at(float rise);
    }

    static final int[] FULL_BRIGHT = { LightTexture.FULL_BRIGHT, LightTexture.FULL_BRIGHT, LightTexture.FULL_BRIGHT, LightTexture.FULL_BRIGHT };
    /** How much of the metal's own colour the brightest heat takes. */
    private static final float DARKENING = 0.55F;

    private ShellPainter() {}

    /** @param pose at the ground centre, {@code middle} */
    static void draw(ShellMesh shell, List<ShellMesh.Face> faces, Level level, BlockPos middle, Block casing, Heat heat, float glow, PoseStack pose,
                     MultiBufferSource buffers) {
        int[] lights = new int[4 * shell.height + 1];
        int away = (int) shell.width + 1;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int corner = 0; corner < 4; corner++) {
            int x = corner < 2 ? -away : away, z = corner == 0 || corner == 3 ? -away : away;
            for (int up = 0; up < shell.height; up++) {
                lights[4 * up + corner] = LevelRenderer.getLightColor(level, at.setWithOffset(middle, x, up, z));
            }
        }
        lights[4 * shell.height] = LevelRenderer.getLightColor(level, at.setWithOffset(middle, 0, shell.height, 0));

        VertexConsumer out = buffers.getBuffer(RenderType.solid());
        List<ShellMesh.Face> hot = new ArrayList<>(faces.size());
        float[] shares = new float[4];
        int[] corners = new int[4];
        for (ShellMesh.Face face : faces) {
            if (face.cover() != null && !level.getBlockState(at.setWithOffset(middle, face.cover())).is(casing)) continue;
            for (int i = 0; i < 4; i++) {
                shares[i] = face.glow() == null ? 1 : 1 - DARKENING * heat.at(face.rise()[i]);
                corners[i] = lights[face.zone()];
            }
            out.putBulkData(pose.last(), face.quad(), shares, face.red(), face.green(), face.blue(), 1, corners, OverlayTexture.NO_OVERLAY, false);
            if (face.glow() != null) hot.add(face);
        }
        if (glow > 0) {
            VertexConsumer red = buffers.getBuffer(RenderType.eyes(InventoryMenu.BLOCK_ATLAS));
            float green = Mth.lerp(glow, 0.02F, 0.45F), blue = Mth.lerp(glow, 0.01F, 0.08F);
            for (ShellMesh.Face face : hot) {
                for (int i = 0; i < 4; i++) shares[i] = heat.at(face.rise()[i]);
                red.putBulkData(pose.last(), face.glow(), shares, 1, green, blue, 1, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, false);
            }
        }
    }
}
