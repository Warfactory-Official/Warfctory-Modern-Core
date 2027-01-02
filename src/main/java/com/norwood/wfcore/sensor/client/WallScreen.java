package com.norwood.wfcore.sensor.client;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.entity.BlockEntity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.wf.gemrender.direct.DirectPass;
import com.wf.gemrender.direct.DirectRenderer;
import com.wf.gemrender.direct.DrawLook;
import com.wf.gemrender.direct.TextureSlots;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.gltf.NodeTable;
import com.wf.gemrender.texture.Paint;
import com.wf.gemrender.texture.VariantUv;
import com.wf.wflib.ui.api.UiContext;
import com.wf.wflib.ui.api.UiLayout;
import com.wf.wflib.ui.api.WorldScreens;

import org.joml.Matrix4f;

/** Framed screen over the 2x2 or 3x2 blocks beside a controller, the lower row one below it. Places as in tools/wall_screen_model.py. */
public final class WallScreen {

    /** Side of the controller as the viewer sees it. */
    public static final int RIGHT = -1, LEFT = 1;

    private static final MachineModel FRAME = new MachineModel(WFCore.id("model/wall_screen.glb"));
    private static final MachineModel WIDE_FRAME = new MachineModel(WFCore.id("model/wall_screen_wide.glb"));
    private static final float BORDER = 2 / 16F, HEIGHT = 24 / 16F, MIDDLE = 18 / 16F, PROUD = 0.02F;

    private WallScreen() {}

    /**
     * @param pose  middle of the controller's foot, its front toward -Z
     * @param units width of {@code layout}; more than {@link StationDisplay#WIDTH} = 3 blocks wide
     */
    public static void draw(PoseStack pose, MultiBufferSource buffers, BlockEntity machine, int side, boolean lit, int light, UiLayout layout,
                            UiContext context, int units, int fps) {
        pose.pushPose();
        int blocks = units > StationDisplay.WIDTH ? 3 : 2;
        pose.translate(side * (0.5F + blocks / 2F), -1, -0.5F);
        GemRenderGltfModel model = (blocks == 3 ? WIDE_FRAME : FRAME).model();
        if (model != null) {
            Matrix4f[] palette = model.newPalette();
            NodeTable nodes = model.layout().nodeTable();
            for (int slot = 0; slot < palette.length; slot++) {
                palette[slot].identity();
                if (nodes.nodeName(slot).equals(lit ? "dark" : "lit")) {
                    StationRenderer.hide(palette[slot]);
                }
            }
            DirectRenderer.submitPalette(model, palette, null, new Matrix4f(pose.last().pose()), light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF,
                    DirectPass.LEVEL, VariantUv.NONE, TextureSlots.NONE, DrawLook.BODY, Paint.NONE, model.paintReference(), null);
        }
        pose.translate(0, MIDDLE, -PROUD);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        WorldScreens.draw(pose, buffers, machine, layout, context, blocks - 2 * BORDER, HEIGHT, units, fps);
        pose.popPose();
    }
}
