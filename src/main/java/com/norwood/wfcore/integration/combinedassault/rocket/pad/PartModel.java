package com.norwood.wfcore.integration.combinedassault.rocket.pad;

import net.minecraft.client.renderer.texture.OverlayTexture;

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

import org.joml.Matrix4f;

/** One node of a model, drawn alone. */
final class PartModel {

    private final MachineModel asset;
    private final String node;
    private GemRenderGltfModel posed;
    private Matrix4f[] palette;

    PartModel(String model, String node) {
        this.asset = new MachineModel(WFCore.id("model/" + model + ".glb"));
        this.node = node;
    }

    /** {@code at}: pivot in place, motion applied. */
    void draw(Matrix4f at, int light) {
        GemRenderGltfModel model = asset.model();
        if (model == null) {
            return;
        }
        if (model != posed) {
            Matrix4f[] rest = model.restPalette();
            NodeTable nodes = model.layout().nodeTable();
            for (int slot = 0; slot < nodes.nodeCount(); slot++) {
                if (!node.equals(nodes.nodeName(slot))) {
                    rest[slot].zero().m33(1);
                }
            }
            palette = rest;
            posed = model;
        }
        DirectRenderer.submitPalette(model, palette, null, at, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, DirectPass.LEVEL,
                VariantUv.NONE, TextureSlots.NONE, DrawLook.BODY, Paint.NONE, model.paintReference(), null);
    }
}
