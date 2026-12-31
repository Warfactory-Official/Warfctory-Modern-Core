package com.norwood.wfcore.radar.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.common.machine.DeepScannerMachine;
import com.wf.gemrender.direct.DirectPass;
import com.wf.gemrender.direct.DirectRenderer;
import com.wf.gemrender.direct.DrawLook;
import com.wf.gemrender.direct.TextureSlots;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.gltf.NodeTable;
import com.wf.gemrender.texture.Paint;
import com.wf.gemrender.texture.VariantUv;
import com.wf.wflib.ui.api.WorldScreens;

import org.joml.Matrix4f;

/** Places as in tools/deep_scanner_model.py. */
public class DeepScannerRenderer implements BlockEntityRenderer<DeepScannerMachine> {

    private static final MachineModel MODEL = new MachineModel(WFCore.id("model/deep_scanner.glb"));
    private static final int VIEW_DISTANCE = 256, DISPLAY_FPS = 15;
    private static final float PX = 1 / 16F, PROUD = 0.004F, SCREEN_WIDTH = 14 * PX, SCREEN_HEIGHT = 12 * PX;
    private static final int CENTRE = 3, TOP = 10, FLASH = 24, DUST = 36;
    private static final float REST = 0.36F, TRAVEL = 5.2F, EYE = 2.75F, DRUM_Y = 11.05F, DRUM_R = 0.7F;

    public DeepScannerRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(DeepScannerMachine scanner, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!scanner.isFormed()) {
            return;
        }
        Direction front = scanner.getFrontFacing();
        BlockPos pos = scanner.getBlockPos();
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - front.toYRot()));
        GemRenderGltfModel model = MODEL.model();
        if (model != null) {
            long now = scanner.getLevel().getGameTime();
            float up = scanner.lift(now + (double) partialTick) * TRAVEL, drum = up / DRUM_R;
            boolean lit = scanner.isPowered() && (!scanner.isScanning() || scanner.sinceBlow() < FLASH);
            Matrix4f[] palette = model.newPalette();
            NodeTable nodes = model.layout().nodeTable();
            for (int slot = 0; slot < palette.length; slot++) {
                Matrix4f m = palette[slot].identity();
                String name = nodes.nodeName(slot);
                switch (name) {
                    case "weight" -> m.translation(0, REST + up, CENTRE);
                    case "rope" -> m.translation(0, REST + EYE + up, CENTRE).scale(1, DRUM_Y - REST - EYE - up, 1);
                    case "drum", "flange_left", "flange_right" -> m.translation(0, DRUM_Y, CENTRE + DRUM_R).rotateZ(-(float) Math.PI / 2).rotateY(-drum);
                    default -> {}
                }
                if (name.equals("lit") && !lit || name.equals("dark") && lit) {
                    m.zero().m33(1);
                }
            }
            if (scanner.takeStrike()) {
                dust(scanner, front);
            }
            DirectRenderer.submitPalette(model, palette, null, new Matrix4f(pose.last().pose()).translate(0, -1, 0),
                    LevelRenderer.getLightColor(scanner.getLevel(), pos.above(TOP).relative(front.getOpposite(), CENTRE)),
                    OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, DirectPass.LEVEL, VariantUv.NONE, TextureSlots.NONE, DrawLook.BODY, Paint.NONE,
                    model.paintReference(), null);
        }
        pose.translate(0, 0.5F, -0.5F - PROUD);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        WorldScreens.draw(pose, buffers, scanner, DeepScannerDisplay.LAYOUT, subject -> subject == DeepScannerDisplay.SCANNER ? scanner : null, SCREEN_WIDTH,
                SCREEN_HEIGHT, DeepScannerDisplay.WIDTH, DISPLAY_FPS);
        pose.popPose();
    }

    private static void dust(DeepScannerMachine scanner, Direction front) {
        Vec3 at = Vec3.atBottomCenterOf(scanner.getBlockPos().relative(front.getOpposite(), CENTRE).below());
        var stone = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GRAVEL.defaultBlockState());
        for (int i = 0; i < DUST; i++) {
            double a = Math.PI * 2 * i / DUST, x = Math.cos(a), z = Math.sin(a);
            scanner.getLevel().addParticle(i % 3 == 0 ? ParticleTypes.CLOUD : stone, at.x + x * 1.5, at.y + 0.2, at.z + z * 1.5, x * 0.12, 0.05, z * 0.12);
        }
    }

    @Override
    public boolean shouldRenderOffScreen(DeepScannerMachine scanner) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    @Override
    public AABB getRenderBoundingBox(DeepScannerMachine scanner) {
        return new AABB(scanner.getBlockPos()).inflate(7, 2, 7).expandTowards(0, 12, 0);
    }
}
