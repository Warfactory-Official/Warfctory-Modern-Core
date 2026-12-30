package com.norwood.wfcore.client.render.gltf;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

import com.wf.gemrender.direct.DirectPass;
import com.wf.gemrender.direct.DirectRenderer;
import com.wf.gemrender.direct.DrawLook;
import com.wf.gemrender.direct.StaticMesh;
import com.wf.gemrender.direct.TextureSlots;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.gltf.GltfMesh;
import com.wf.gemrender.gltf.MeshGeometry;
import com.wf.gemrender.gltf.skin.BoneAttributeCodec;
import com.wf.gemrender.texture.VariantUv;
import dev.engine_room.flywheel.api.model.Model;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** A model of named parts on one sheet, from which machines of variable shape put their meshes together. */
public final class MeshKit {

    private final MachineModel asset;
    @Nullable
    private Parts parts;

    public MeshKit(ResourceLocation asset) {
        this.asset = new MachineModel(asset);
    }

    /** The parts, another object after every resource reload; null until imported. */
    @Nullable
    public Parts parts() {
        GemRenderGltfModel kit = asset.model();
        if (kit == null) return null;
        if (parts == null || parts.kit != kit) {
            if (parts != null) parts.shared.values().forEach(DirectRenderer::release);
            parts = new Parts(kit);
        }
        return parts;
    }

    public static final class Parts {

        private final GemRenderGltfModel kit;
        private final Map<String, float[]> triangles = new HashMap<>();
        private final Map<String, GemRenderGltfModel> shared = new HashMap<>();
        private final TextureSlots sheet;

        private Parts(GemRenderGltfModel kit) {
            this.kit = kit;
            ResourceLocation texture = null;
            for (Model.ConfiguredMesh each : kit.model().meshes()) {
                if (!(each.mesh() instanceof GltfMesh part)) continue;
                texture = each.material().texture();
                MeshGeometry g = part.geometry();
                Map<String, Integer> corners = new HashMap<>();
                for (int i = 0; i < g.indexCount(); i++) corners.merge(name(g, i), 1, Integer::sum);
                corners.forEach((name, count) -> triangles.put(name, new float[count * 8]));
                corners.clear();
                for (int i = 0; i < g.indexCount(); i++) {
                    String name = name(g, i);
                    float[] to = triangles.get(name);
                    int at = 8 * (corners.merge(name, 1, Integer::sum) - 1), v = g.index(i);
                    for (int axis = 0; axis < 3; axis++) {
                        to[at + axis] = g.position(v, axis);
                        to[at + 5 + axis] = g.normal(v, axis);
                    }
                    to[at + 3] = g.texCoord(v, 0);
                    to[at + 4] = g.texCoord(v, 1);
                }
            }
            sheet = TextureSlots.all(texture);
        }

        private String name(MeshGeometry g, int index) {
            return kit.layout().nodeTable().nodeName(BoneAttributeCodec.unpackJoint(g.packedJoints(g.index(index)), 0));
        }

        /** Puts one mesh together; the caller releases it. */
        public GemRenderGltfModel build(String name, Consumer<Assembly> how) {
            return build(name, StaticMesh.Alpha.OPAQUE, how);
        }

        private GemRenderGltfModel build(String name, StaticMesh.Alpha alpha, Consumer<Assembly> how) {
            Assembly assembly = new Assembly(name, alpha);
            how.accept(assembly);
            return assembly.mesh.build();
        }

        /** The mesh kept under {@code key}, put together when first asked for. */
        public GemRenderGltfModel shared(String key, Consumer<Assembly> how) {
            GemRenderGltfModel mesh = shared.get(key);
            if (mesh == null) shared.put(key, mesh = build(key, how));
            return mesh;
        }

        /** A part on its own. */
        public GemRenderGltfModel part(String name) {
            return shared(name, assembly -> assembly.put(name, new Matrix4f()));
        }

        /** Draws a part seen through by the sheet's alpha, from both sides: after machines, before flames and smoke. */
        public void pane(String name, Matrix4f pose, int light) {
            pane(name, pose, light, 0xFFFFFFFF);
        }

        /** @param argb its alpha thins the part */
        public void pane(String name, Matrix4f pose, int light, int argb) {
            GemRenderGltfModel mesh = shared.get(name);
            if (mesh == null) shared.put(name, mesh = build(name, StaticMesh.Alpha.BLENDED, assembly -> assembly.put(name, new Matrix4f())));
            GemRenderGltfModel glass = mesh;
            Matrix4f now = new Matrix4f(pose);
            Panes.add(() -> draw(glass, now, light, argb));
        }

        public void draw(GemRenderGltfModel mesh, Matrix4f pose, int light, int argb) {
            DirectRenderer.submit(mesh, null, 0, pose, light, OverlayTexture.NO_OVERLAY, argb, DirectPass.LEVEL, VariantUv.NONE, sheet, DrawLook.BODY);
        }

        public final class Assembly {

            private final StaticMesh.Builder mesh;

            private Assembly(String name, StaticMesh.Alpha alpha) {
                mesh = StaticMesh.builder(name);
                mesh.section("sheet", alpha, alpha == StaticMesh.Alpha.BLENDED);
            }

            /** @param at rigid, or stretched along the axes of parts whose faces lie square to them */
            public Assembly put(String part, Matrix4f at) {
                float[] t = triangles.get(part);
                Vector3f p = new Vector3f(), n = new Vector3f();
                int[] corner = new int[3];
                for (int i = 0; i < t.length; i += 24) {
                    for (int k = 0; k < 3; k++) {
                        int v = i + 8 * k;
                        at.transformPosition(p.set(t[v], t[v + 1], t[v + 2]));
                        at.transformDirection(n.set(t[v + 5], t[v + 6], t[v + 7])).normalize();
                        corner[k] = mesh.vertex(p.x, p.y, p.z, t[v + 3], t[v + 4], n.x, n.y, n.z, 0xFFFFFFFF);
                    }
                    mesh.triangle(corner[0], corner[1], corner[2]);
                }
                return this;
            }
        }
    }
}
