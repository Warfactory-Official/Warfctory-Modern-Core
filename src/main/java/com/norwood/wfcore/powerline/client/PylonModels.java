package com.norwood.wfcore.powerline.client;

import net.minecraft.resources.ResourceLocation;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.powerline.PylonKind;
import com.wf.gemrender.asset.GemRenderModels;
import com.wf.gemrender.asset.ModelCache;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.rig.RigBuilder;
import com.wf.gemrender.rig.RigGeometry;
import com.wf.gemrender.rig.WavefrontObj;
import dev.engine_room.flywheel.lib.material.CutoutShaders;
import dev.engine_room.flywheel.lib.material.SimpleMaterial;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** NTM pylon objs as static GemRender rigs; per-model textures, not the block atlas. */
public final class PylonModels {

    private record Spec(String obj, List<String> groups, String texture, boolean doubleSided) {}

    private static final Map<PylonKind, ModelCache.Handle<GemRenderGltfModel>> HANDLES = new EnumMap<>(PylonKind.class);

    private PylonModels() {}

    private static Spec spec(PylonKind kind) {
        return switch (kind) {
            case CONNECTOR -> new Spec("connector", List.of(), "connector", false);
            case CONNECTOR_SUPER -> new Spec("connector_super", List.of(), "connector_super", false);
            case LINE_BUSHING -> new Spec("line_bushing", List.of(), "line_bushing", false);
            case PYLON_WOOD -> new Spec("pylon", List.of("Pylon"), "pylon", true);
            case PYLON_STEEL -> new Spec("pylon", List.of("Pylon_steel"), "pylon_steel", true);
            case MEDIUM_WOOD -> new Spec("pylon_medium", List.of("Pylon"), "pylon_medium", false);
            case MEDIUM_WOOD_TRANSFORMER -> new Spec("pylon_medium", List.of("Pylon", "Transformer"), "pylon_medium", false);
            case MEDIUM_STEEL -> new Spec("pylon_medium", List.of("Pylon"), "pylon_medium_steel", false);
            case MEDIUM_STEEL_TRANSFORMER -> new Spec("pylon_medium", List.of("Pylon", "Transformer"), "pylon_medium_steel", false);
            case LARGE -> new Spec("pylon_large", List.of(), "pylon_large", true);
        };
    }

    public static void declare() {
        for (PylonKind kind : PylonKind.VALUES) handle(kind);
    }

    static synchronized ModelCache.Handle<GemRenderGltfModel> handle(PylonKind kind) {
        return HANDLES.computeIfAbsent(kind, k -> GemRenderModels.built(WFCore.id("rig/powerline/" + k.id),
                id -> build(k, spec(k))));
    }

    private static GemRenderGltfModel build(PylonKind kind, Spec spec) throws Exception {
        Map<String, RigGeometry> groups = WavefrontObj.load(WFCore.id("models/powerline/" + spec.obj + ".obj"));
        RigBuilder rig = new RigBuilder("powerline/" + kind.id);
        int root = rig.bone("root", RigBuilder.ROOT, 0, 0, 0);
        rig.table();
        if (spec.groups.isEmpty()) rig.attachAll(root, groups, null);
        else for (String g : spec.groups) rig.attach(root, groups, g);
        ResourceLocation texture = WFCore.id("textures/powerline/" + spec.texture + ".png");
        return rig.build(SimpleMaterial.builder().texture(texture).mipmap(false)
                .cutout(CutoutShaders.ONE_TENTH).backfaceCulling(!spec.doubleSided).build(), Map.of());
    }
}
