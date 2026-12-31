package com.norwood.wfcore.power.solaris.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FastColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.power.solaris.MirrorBlock;
import com.norwood.wfcore.power.solaris.SolarisMachine;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Copper on the tower, the receiver on top and the light that falls on it. */
class SolarisRenderer implements BlockEntityRenderer<SolarisMachine> {

    private static final int WHITE = 0xFFFFFFFF, COLD = 0xFF4A4038, WARM = 0xFFE8641C, HOT = 0xFFFFD27A;
    private static final int BELT_EVERY = 3;
    private static final float BEAM = 0.55F;

    SolarisRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SolarisMachine tower, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        MeshKit.Parts kit = SolarisClient.KIT.parts();
        if (!tower.isFormed() || kit == null) return;
        BlockPos from = tower.getBlockPos(), crown = tower.crown().subtract(from);
        int layers = tower.layers(), lit = LevelRenderer.getLightColor(tower.getLevel(), tower.crown().above(5)), side = LevelRenderer.getLightColor(tower.getLevel(), tower.crown().relative(tower.getFrontFacing(), 2));
        Matrix4f top = new Matrix4f(pose.last().pose()).translate(crown.getX() + 0.5F, crown.getY(), crown.getZ() + 0.5F);
        kit.draw(kit.shared("copper" + layers, copper -> {
            for (int down = 1; down <= layers + 1; down++) copper.put("strip", new Matrix4f().translate(0, -down, 0));
            copper.put("strip_top", new Matrix4f());
            copper.put("belt", new Matrix4f().translate(0, -layers - 0.88F, 0));
            for (int up = BELT_EVERY; up <= layers; up += BELT_EVERY) copper.put("belt", new Matrix4f().translate(0, up - layers - 1, 0));
        }), top, side, WHITE);
        kit.draw(kit.part("crown"), top, lit, WHITE);
        float glow = tower.needles.at(SolarisMachine.GLOW, partialTick);
        int colour = glow < 0.4F ? FastColor.ARGB32.lerp(glow / 0.4F, COLD, WARM) : FastColor.ARGB32.lerp((glow - 0.4F) / 0.6F, WARM, HOT);
        kit.draw(kit.part("core"), top, glow > 0.02F ? LightTexture.FULL_BRIGHT : lit, colour);
        kit.pane("glass", top, lit);
        float strength = tower.readout(SolarisMachine.STRENGTH) / 100F;
        if (strength <= 0) return;
        int shine = FastColor.ARGB32.color(Math.round(255 * strength), 255, 255, 255);
        for (int i = 0; i < tower.beamCount(); i++) {
            Vec3 eye = tower.beam(i).getBottomCenter().add(0, MirrorBlock.GLASS, 0), way = tower.target(eye).subtract(eye), at = eye.subtract(Vec3.atLowerCornerOf(from));
            Matrix4f beam = new Matrix4f(pose.last().pose()).translate((float) at.x, (float) at.y, (float) at.z)
                    .rotate(new Quaternionf().rotationTo(new Vector3f(0, 0, 1), way.toVector3f().normalize())).scale(BEAM, BEAM, (float) way.length());
            kit.pane("beam", beam, LightTexture.FULL_BRIGHT, shine);
        }
    }

    @Override
    public boolean shouldRenderOffScreen(SolarisMachine tower) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(SolarisMachine tower) {
        return tower.bounds();
    }
}
