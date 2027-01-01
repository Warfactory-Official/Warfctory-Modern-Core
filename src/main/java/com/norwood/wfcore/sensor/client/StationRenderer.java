package com.norwood.wfcore.sensor.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.sensor.SensorStationMachine;
import com.wf.gemrender.direct.DirectPass;
import com.wf.gemrender.direct.DirectRenderer;
import com.wf.gemrender.direct.DrawLook;
import com.wf.gemrender.direct.TextureSlots;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.gltf.NodeTable;
import com.wf.gemrender.texture.Paint;
import com.wf.gemrender.texture.VariantUv;

import org.joml.Matrix4f;

/** Model space: origin = foot of the block under the controller, front -Z. */
abstract class StationRenderer<T extends SensorStationMachine> implements BlockEntityRenderer<T> {

    static final float QUARTER = (float) (Math.PI / 2);
    private static final int VIEW_DISTANCE = 128, DISPLAY_FPS = 10;
    private static final float BLINK = 30;

    private final MachineModel rig;
    private final StationDisplay<T> display;
    private final int side;

    StationRenderer(String model, StationDisplay<T> display) {
        this(model, display, WallScreen.RIGHT);
    }

    StationRenderer(String model, StationDisplay<T> display, int side) {
        rig = new MachineModel(WFCore.id("model/" + model + ".glb"));
        this.display = display;
        this.side = side;
    }

    abstract void pose(T station, float partialTick, NodeTable nodes, Matrix4f[] palette);

    void more(T station, float partialTick, Matrix4f at, int light) {}

    static boolean lampLit(SensorStationMachine station, float partialTick) {
        long now = station.getLevel().getGameTime();
        return switch (station.getStatus()) {
            case ONLINE -> (now + partialTick) % BLINK > 3;
            case STARTING -> now / 10 % 2 == 0;
            default -> false;
        };
    }

    static void hide(Matrix4f m) {
        m.zero().m33(1);
    }

    @Override
    public final void render(T station, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!station.isFormed()) {
            return;
        }
        Direction front = station.getFrontFacing();
        BlockPos pos = station.getBlockPos();
        int lit = Math.max(LevelRenderer.getLightColor(station.getLevel(), pos.relative(front)),
                LevelRenderer.getLightColor(station.getLevel(), pos.above()));
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - front.toYRot()));
        GemRenderGltfModel model = rig.model();
        if (model != null) {
            Matrix4f[] palette = model.newPalette();
            pose(station, partialTick, model.layout().nodeTable(), palette);
            DirectRenderer.submitPalette(model, palette, null, new Matrix4f(pose.last().pose()).translate(0, -1, 0), lit,
                    OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, DirectPass.LEVEL, VariantUv.NONE, TextureSlots.NONE, DrawLook.BODY, Paint.NONE,
                    model.paintReference(), null);
        }
        more(station, partialTick, new Matrix4f(pose.last().pose()).translate(0, -1, 0), lit);
        WallScreen.draw(pose, buffers, station, side, lampLit(station, partialTick), LevelRenderer.getLightColor(station.getLevel(), pos.relative(front)),
                display.layout, subject -> subject == display.subject ? station : null, StationDisplay.WIDTH, DISPLAY_FPS);
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(T station) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }
}
