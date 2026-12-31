package com.norwood.wfcore.gunworks.client;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.gunworks.GunworksMachine;
import com.wf.gemrender.direct.DirectPass;
import com.wf.gemrender.direct.DirectRenderer;
import com.wf.gemrender.direct.DrawLook;
import com.wf.gemrender.direct.TextureSlots;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.gltf.NodeTable;
import com.wf.gemrender.texture.Paint;
import com.wf.gemrender.texture.VariantUv;

import org.joml.Matrix4f;

/** Models of tools/gunworks_models.py: foot of the controller, front -Z. */
abstract class GunworksRenderer<T extends GunworksMachine> implements BlockEntityRenderer<T> {

    private static final int VIEW_DISTANCE = 96;
    private static final Map<GemRenderGltfModel, Matrix4f[]> RESTS = new WeakHashMap<>();

    private final MachineModel rig;
    private final MonitorDisplay<T> display;
    private final int side, up, back, reach, height;

    GunworksRenderer(String model, MonitorDisplay<T> display, int side, int up, int back, int reach, int height) {
        rig = new MachineModel(WFCore.id("model/" + model + ".glb"));
        this.display = display;
        this.side = side;
        this.up = up;
        this.back = back;
        this.reach = reach;
        this.height = height;
    }

    /** @param at rest place of the node, to change. @return drawn */
    abstract boolean pose(T machine, float partialTick, String node, Matrix4f at);

    int light(T machine, int found) {
        return found;
    }

    void more(T machine, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {}

    @Override
    public void render(T machine, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!machine.isFormed()) {
            return;
        }
        int lit = light(machine, LevelRenderer.getLightColor(machine.getLevel(), machine.cell(0, 2, 0)));
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - machine.getFrontFacing().toYRot()));
        GemRenderGltfModel model = rig.model();
        if (model != null) {
            Matrix4f[] palette = model.newPalette(), rest = rest(model);
            NodeTable nodes = model.layout().nodeTable();
            for (int slot = 0; slot < palette.length; slot++) {
                if (!pose(machine, partialTick, nodes.nodeName(slot), palette[slot].set(rest[slot]))) {
                    palette[slot].zero().m33(1);
                }
            }
            submit(model, palette, new Matrix4f(pose.last().pose()), lit);
        }
        more(machine, partialTick, pose, buffers, lit);
        display.draw(pose, buffers, machine, side, up, back);
        pose.popPose();
    }

    static void submit(GemRenderGltfModel model, Matrix4f[] palette, Matrix4f at, int light) {
        DirectRenderer.submitPalette(model, palette, null, at, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, DirectPass.LEVEL, VariantUv.NONE,
                TextureSlots.NONE, DrawLook.BODY, Paint.NONE, model.paintReference(), null);
    }

    static Matrix4f[] rest(GemRenderGltfModel model) {
        return RESTS.computeIfAbsent(model, GemRenderGltfModel::restPalette);
    }

    /** 0 before {@code from}, 1 after {@code to}, eased. */
    static float ease(float at, float from, float to) {
        return (float) Mth.smoothstep(Math.clamp((at - from) / (to - from), 0, 1));
    }

    @Override
    public boolean shouldRenderOffScreen(T machine) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    @Override
    public AABB getRenderBoundingBox(T machine) {
        return new AABB(machine.getBlockPos()).inflate(reach, 0, reach).expandTowards(0, height, 0);
    }
}
