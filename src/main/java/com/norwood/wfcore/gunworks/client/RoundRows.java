package com.norwood.wfcore.gunworks.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import com.wf.gemrender.direct.DirectPass;
import com.wf.gemrender.direct.DirectRenderer;
import com.wf.gemrender.direct.DrawLook;
import com.wf.gemrender.direct.StaticMesh;
import com.wf.gemrender.direct.TextureSlots;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.gltf.GltfMesh;
import com.wf.gemrender.gltf.MeshGeometry;
import com.wf.gemrender.texture.VariantUv;

import dev.engine_room.flywheel.api.model.Model;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;

/** WFLib rounds or cases standing in a row along Z as one mesh, turned from the profile of WFLib's own model with fewer sides. */
final class RoundRows {

    private static final int SIDES = 8, PLAIN = 0xFFFFFFFF, POWDER = 0xFF605040;
    private static final Map<GemRenderGltfModel, Row> ROWS = new WeakHashMap<>(), FILLED = new WeakHashMap<>();

    private record Row(GemRenderGltfModel mesh, TextureSlots texture) {}

    /** From ring to ring: along the round, radius, texture, outward normal. */
    private record Band(float z0, float r0, float z1, float r1, float u, float v, float out, float along) {}

    private RoundRows() {}

    /** @param filled cases with powder at the mouth */
    static void draw(GemRenderGltfModel round, boolean filled, int count, float gap, Matrix4f at, int light) {
        Row row = (filled ? FILLED : ROWS).computeIfAbsent(round, made -> build(made, filled, count, gap));
        DirectRenderer.submit(row.mesh, null, 0, at, light, OverlayTexture.NO_OVERLAY, PLAIN, DirectPass.LEVEL, VariantUv.NONE, row.texture, DrawLook.BODY);
    }

    private static Row build(GemRenderGltfModel round, boolean filled, int count, float gap) {
        List<Band> bands = new ArrayList<>();
        ResourceLocation texture = null;
        for (Model.ConfiguredMesh part : round.model().meshes()) {
            if (part.mesh() instanceof GltfMesh mesh) {
                texture = part.material().texture();
                profile(mesh.geometry(), bands);
            }
        }
        if (filled) {
            float mouth = (float) bands.stream().mapToDouble(Band::z1).max().orElse(0), z = mouth * 0.985F;
            Band brass = bands.getFirst();
            float r = (float) bands.stream().filter(band -> band.z1 >= mouth - 1e-5F).mapToDouble(Band::r1).max().orElse(0);
            bands.add(new Band(z, 0, z, r, brass.u, brass.v, 0, 1));
        }
        StaticMesh.Builder mesh = StaticMesh.builder("round_row");
        mesh.section("palette", StaticMesh.Alpha.OPAQUE, false);
        for (int i = 0; i < count; i++) {
            float middle = (i - (count - 1) / 2F) * gap;
            for (int k = 0; k < bands.size(); k++) {
                band(mesh, bands.get(k), middle, filled && k == bands.size() - 1 ? POWDER : PLAIN);
            }
        }
        return new Row(mesh.build(), TextureSlots.all(texture));
    }

    /** WFLib turns its rounds about Z and starts every ring at y = 0: neighbouring vertices there = one band. */
    private static void profile(MeshGeometry g, List<Band> bands) {
        for (int v = 0; v + 1 < g.vertexCount(); v++) {
            float r0 = g.position(v, 0), r1 = g.position(v + 1, 0), z0 = g.position(v, 2), z1 = g.position(v + 1, 2);
            if (g.position(v, 1) == 0 && g.position(v + 1, 1) == 0 && r0 >= 0 && r1 >= 0 && r0 + r1 > 0 && (r0 != r1 || z0 != z1)) {
                bands.add(new Band(z0, r0, z1, r1, g.texCoord(v + 1, 0), g.texCoord(v + 1, 1), g.normal(v + 1, 0), g.normal(v + 1, 2)));
            }
        }
    }

    private static void band(StaticMesh.Builder mesh, Band b, float middle, int colour) {
        int[] low = new int[SIDES + 1], high = new int[SIDES + 1];
        for (int i = 0; i <= SIDES; i++) {
            float c = Mth.cos(Mth.TWO_PI * i / SIDES), s = Mth.sin(Mth.TWO_PI * i / SIDES);
            low[i] = mesh.vertex(b.r0 * c, b.z0, middle - b.r0 * s, b.u, b.v, b.out * c, b.along, -b.out * s, colour);
            high[i] = mesh.vertex(b.r1 * c, b.z1, middle - b.r1 * s, b.u, b.v, b.out * c, b.along, -b.out * s, colour);
        }
        boolean outward = b.out * (b.z1 - b.z0) - b.along * (b.r1 - b.r0) >= 0;
        for (int i = 0; i < SIDES; i++) {
            if (outward) {
                mesh.quad(low[i], low[i + 1], high[i + 1], high[i]);
            } else {
                mesh.quad(low[i], high[i], high[i + 1], low[i + 1]);
            }
        }
    }
}
