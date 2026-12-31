package com.norwood.wfcore.radar.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.common.machine.RadarMachine;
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

/** Places as in tools/large_radar_model.py. */
public class RadarRenderer implements BlockEntityRenderer<RadarMachine> {

    private static final MachineModel MODEL = new MachineModel(WFCore.id("model/large_radar.glb"));
    private static final int VIEW_DISTANCE = 256, DISPLAY_FPS = 15, BLINK = 40;
    private static final float PX = 1 / 16F, PROUD = 0.004F, SCREEN_WIDTH = 14 * PX, SCREEN_HEIGHT = 12 * PX;
    private static final float BEARING_Y = 37, AXIS_Z = 5, RELAY_Y = 20.9F;
    private static final float[][] RELAYS = { { -7, -2 }, { 7, -2 }, { 7, 12 } };
    private static final int TOP = 36;

    public RadarRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(RadarMachine radar, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!radar.isFormed()) {
            return;
        }
        Direction front = radar.getFrontFacing();
        BlockPos pos = radar.getBlockPos();
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - front.toYRot()));
        GemRenderGltfModel model = MODEL.model();
        if (model != null) {
            long now = radar.getLevel().getGameTime();
            float turn = (float) Math.toRadians(-radar.turn(now + (double) partialTick));
            float[] relays = radar.aimRelays(now + (double) partialTick);
            boolean lit = radar.isPowered() && now % BLINK < BLINK / 2;
            Matrix4f[] palette = model.newPalette();
            NodeTable nodes = model.layout().nodeTable();
            for (int slot = 0; slot < palette.length; slot++) {
                Matrix4f m = palette[slot].identity();
                String name = nodes.nodeName(slot);
                switch (name) {
                    case "body", "lamps" -> {}
                    case "rotor", "lit", "dark" -> m.translation(0, BEARING_Y, AXIS_Z).rotateY(turn);
                    default -> {
                        int relay = name.charAt(name.length() - 1) - '0';
                        m.translation(RELAYS[relay][0], RELAY_Y, RELAYS[relay][1]);
                        if (name.startsWith("relay")) {
                            m.rotateY((float) Math.toRadians(-relays[relay])).rotateX((float) -Math.PI / 2);
                        } else if (name.startsWith("linked") != (radar.isPowered() && relay < radar.getSessionTargetCount() && radar.isPlaced(relay))) {
                            m.zero().m33(1);
                        }
                    }
                }
                if (name.equals("lit") && !lit || name.equals("dark") && lit) {
                    m.zero().m33(1);
                }
            }
            DirectRenderer.submitPalette(model, palette, null, new Matrix4f(pose.last().pose()).translate(0, -1, 0),
                    LevelRenderer.getLightColor(radar.getLevel(), pos.above(TOP).relative(front.getOpposite(), (int) AXIS_Z)),
                    OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, DirectPass.LEVEL, VariantUv.NONE, TextureSlots.NONE, DrawLook.BODY, Paint.NONE,
                    model.paintReference(), null);
        }
        pose.translate(0, 0.5F, -0.5F - PROUD);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        WorldScreens.draw(pose, buffers, radar, RadarDisplay.LAYOUT, subject -> subject == RadarDisplay.RADAR ? radar : null, SCREEN_WIDTH,
                SCREEN_HEIGHT, RadarDisplay.WIDTH, DISPLAY_FPS);
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(RadarMachine radar) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    @Override
    public AABB getRenderBoundingBox(RadarMachine radar) {
        return new AABB(radar.getBlockPos()).inflate(20, 0, 20).expandTowards(0, 58, 0);
    }
}
