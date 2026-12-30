package com.norwood.wfcore.reactor.client;

import net.minecraft.client.renderer.texture.OverlayTexture;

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

import java.util.function.BiConsumer;

/** Draws a reactor model with its named nodes posed by the caller. */
public final class ReactorModels {

    private ReactorModels() {}

    /**
     * @param pose  model space to view space
     * @param argb  tint, {@code 0xFFFFFFFF} for none
     * @param place gets each node's name and an identity matrix to pose; call {@link #hide} to drop the node
     */
    public static void draw(MachineModel asset, Matrix4f pose, int light, int argb, BiConsumer<String, Matrix4f> place) {
        GemRenderGltfModel model = asset.model();
        if (model == null) return;
        Matrix4f[] palette = model.newPalette();
        NodeTable nodes = model.layout().nodeTable();
        for (int slot = 0; slot < palette.length; slot++) {
            place.accept(nodes.nodeName(slot), palette[slot].identity());
        }
        DirectRenderer.submitPalette(model, palette, null, new Matrix4f(pose), light, OverlayTexture.NO_OVERLAY, argb,
                DirectPass.LEVEL, VariantUv.NONE, TextureSlots.NONE, DrawLook.BODY, Paint.NONE, model.paintReference(), null);
    }

    public static void hide(Matrix4f node) {
        node.zero().m33(1);
    }
}
