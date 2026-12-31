package com.norwood.wfcore.client.render.assembly;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

import com.wf.gemrender.direct.DirectPass;
import com.wf.gemrender.direct.DirectRenderer;
import com.wf.gemrender.direct.DrawLook;
import com.wf.gemrender.direct.TextureSlots;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.gltf.NodeTable;
import com.wf.gemrender.texture.Paint;
import com.wf.gemrender.texture.VariantUv;
import com.wf.wflib.drone.api.DroneModels;
import com.wf.wflib.drone.api.client.PartRigs;
import com.wf.wflib.view.api.Rotor;
import com.wf.wflib.view.api.Rotors;
import com.wf.wflib.view.api.client.Rig;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A wflib airframe without its entity, rotors turning. */
final class SiteDrone {

    /** @param rotor per node: the one it turns with, null = none; {@code hub}: that rotor's own rest pose */
    private record Posed(GemRenderGltfModel model, Matrix4f[] rest, @Nullable Rotor[] rotor, Matrix4f[] hub, boolean[] stowed) {

        static Posed of(ResourceLocation id, GemRenderGltfModel model) {
            Matrix4f[] rest = Arrays.stream(model.restPalette()).map(Matrix4f::new).toArray(Matrix4f[]::new);
            NodeTable nodes = model.layout().nodeTable();
            int[] parents = nodes.parentSlots();
            Posed out = new Posed(model, rest, new Rotor[rest.length], new Matrix4f[rest.length], new boolean[rest.length]);
            List<String> stowed = DroneModels.stowed(id);
            for (int slot = 0; slot < Math.min(rest.length, parents.length); slot++) {
                for (int at = slot; at >= 0; at = parents[at]) {
                    String name = nodes.nodeName(at);
                    out.stowed[slot] |= stowed.contains(name);
                    for (Rotor rotor : Rotors.of(id)) {
                        if (rotor.node() != null && rotor.node().equals(name)) {
                            out.rotor[slot] = rotor;
                            out.hub[slot] = rest[at];
                        }
                    }
                }
            }
            return out;
        }
    }

    private static final Map<ResourceLocation, Posed> POSED = new HashMap<>();

    private SiteDrone() {}

    static void draw(ResourceLocation id, Matrix4f pose, float ticks, int light) {
        Rig rig = PartRigs.drone(id);
        if (rig == null) {
            return;
        }
        Posed posed = POSED.get(id);
        if (posed == null || posed.model != rig.model()) {
            posed = Posed.of(id, rig.model());
            POSED.put(id, posed);
        }
        Matrix4f[] palette = posed.model.newPalette();
        for (int slot = 0; slot < palette.length; slot++) {
            Rotor rotor = posed.rotor[slot];
            if (posed.stowed[slot]) {
                palette[slot].scaling(0);
            } else if (rotor == null) {
                palette[slot].set(posed.rest[slot]);
            } else {
                Matrix4f hub = posed.hub[slot];
                palette[slot].set(hub).rotate(rotor.angle(ticks), rotor.axis()).mul(hub.invert(new Matrix4f())).mul(posed.rest[slot]);
            }
        }
        DirectRenderer.submitPalette(posed.model, palette, null, pose, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, DirectPass.LEVEL,
                VariantUv.NONE, TextureSlots.NONE, DrawLook.BODY, Paint.NONE, posed.model.paintReference(), null);
    }
}
