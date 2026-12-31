package com.norwood.wfcore.glyphid.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.glyphid.IncubatorMachine;
import com.wf.wflib.colony.api.GlyphidEggs;
import org.joml.Matrix4f;

/** Pods stand between their two blocks, so parts are about that seam; joints: {@code glyphid_farm/incubator.py}. */
class IncubatorRenderer implements BlockEntityRenderer<IncubatorMachine> {

    private static final int WHITE = 0xFFFFFFFF, DARK = 0xFF6A5A44, BANDS = 12;
    private static final float EGG_Y = 1.75F, EGG_Z = -0.3F, GAUGE = 4;

    @Override
    public void render(IncubatorMachine row, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        MeshKit.Parts kit = GlyphidClient.INCUBATOR.parts();
        if (!row.isFormed() || kit == null) return;
        BlockPos first = row.under(0), from = first.subtract(row.getBlockPos());
        pose.pushPose();
        pose.translate(from.getX() + 0.5, from.getY(), from.getZ() + 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - row.getFrontFacing().toYRot()));
        Matrix4f base = new Matrix4f(pose.last().pose()).translate(0.5F, 0, 0);
        int pods = row.pods();
        float glow = row.needles.at(IncubatorMachine.GLOW, partialTick), time = row.getLevel().getGameTime() % 24_000 + partialTick;
        for (int pod = 0; pod < pods; pod++) {
            int lit = LevelRenderer.getLightColor(row.getLevel(), row.under(pod).above(3));
            Matrix4f at = new Matrix4f(base).translate(2 * pod, 0, 0);
            ResourceLocation caste = row.egg(pod);
            boolean on = caste != null && glow > 0.5F;
            kit.draw(kit.part("pod"), at, lit, WHITE);
            kit.draw(kit.part("lamp"), at, on ? LightTexture.FULL_BRIGHT : lit, on ? WHITE : DARK);
            if (caste != null) {
                float done = row.done(pod), size = 0.75F + 0.25F * done, beat = 1 + (0.01F + 0.04F * done) * Mth.sin(time * (0.08F + 0.25F * done) + pod);
                int inside = LightTexture.pack(Math.max(LightTexture.block(lit), on ? 14 : 0), LightTexture.sky(lit));
                kit.draw(kit.part("nest"), at, inside, WHITE);
                kit.draw(kit.part("egg"), new Matrix4f(at).translate(0, EGG_Y, EGG_Z).scale(size * beat, size / beat, size * beat), inside, 0xFF000000 | GlyphidEggs.color(caste, false));
            }
            kit.pane("glass", at, lit);
        }
        int lit = LevelRenderer.getLightColor(row.getLevel(), first.above(6));
        Matrix4f middle = new Matrix4f(base).translate(pods - 1, 0, 0);
        kit.draw(kit.part("gauge"), middle, lit, WHITE);
        kit.draw(kit.part("bands"), middle, LightTexture.FULL_BRIGHT, WHITE);
        kit.draw(kit.part("pointer"), new Matrix4f(middle).translate(GAUGE * (row.needles.at(IncubatorMachine.FILL_DIAL, partialTick) - 0.5F) * (BANDS - 1) / BANDS, 0, 0), lit, WHITE);
        kit.draw(kit.shared("rail" + pods, rail -> {
            for (int pod = 0; pod < pods; pod++) rail.put("rail", new Matrix4f().translate(2 * pod, 0, 0));
            rail.put("rail_end", new Matrix4f().translate(-1, 0, 0)).put("rail_end", new Matrix4f().translate(2 * pods - 1, 0, 0));
        }), base, lit, WHITE);
        kit.draw(kit.part("arm"), new Matrix4f(base).translate(2 * row.arm(partialTick), 0, 0), lit, WHITE);
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(IncubatorMachine row) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(IncubatorMachine row) {
        return row.structureBounds().inflate(1);
    }
}
