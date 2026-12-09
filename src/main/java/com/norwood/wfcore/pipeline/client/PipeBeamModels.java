package com.norwood.wfcore.pipeline.client;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.common.block.FluidPipeBlock;
import com.gregtechceu.gtceu.common.pipelike.fluidpipe.FluidPipeType;

import net.minecraft.resources.ResourceLocation;

import dev.engine_room.flywheel.api.material.CardinalLightingMode;
import dev.engine_room.flywheel.api.model.Model;
import dev.engine_room.flywheel.api.vertex.MutableVertexList;
import dev.engine_room.flywheel.lib.material.CutoutShaders;
import dev.engine_room.flywheel.lib.material.SimpleMaterial;
import dev.engine_room.flywheel.lib.model.QuadMesh;
import dev.engine_room.flywheel.lib.model.SingleMeshModel;
import org.joml.Vector4f;
import org.joml.Vector4fc;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * GT {@code PipeModel} as instanced unit boxes: side = 1 block along +z, section {@code [-.5,.5]^2} (instance
 * scales to thickness); cap = z=0 face toward -z. UV crop {@code [min,max]} = GT element auto-UV.
 * Side: u along, v across (GT X/Z-axis faces).
 */
final class PipeBeamModels {

    private record Key(ResourceLocation texture, float thickness, boolean cap) {}

    /** GT {@code RESTRICTOR_OFFSET} per side. */
    static final float RESTRICTOR_INFLATE = 0.006f;
    private static final ResourceLocation RESTRICTOR = ResourceLocation.fromNamespaceAndPath("gtceu",
            "textures/block/pipe/blocked/pipe_blocked.png");
    private static final Map<Key, Model> MODELS = new ConcurrentHashMap<>();

    private PipeBeamModels() {}

    static Model side(FluidPipeBlock pipe) {
        return side(pipe.pipeType, wood(pipe));
    }

    static Model cap(FluidPipeBlock pipe) {
        return cap(pipe.pipeType, wood(pipe));
    }

    static Model side(FluidPipeType type, boolean wood) {
        return model(texture(type, wood, false), type.getThickness(), false);
    }

    static Model cap(FluidPipeType type, boolean wood) {
        return model(texture(type, wood, true), type.getThickness(), true);
    }

    /** GT shutter texture over a pipe opening (cap face). */
    static Model restrictorCap(float thickness) {
        return model(RESTRICTOR, thickness, true);
    }

    private static Model model(ResourceLocation texture, float thickness, boolean cap) {
        return MODELS.computeIfAbsent(new Key(texture, thickness, cap), k -> new SingleMeshModel(
                new Mesh(k.thickness, k.cap), SimpleMaterial.builder()
                        .texture(k.texture)
                        .cutout(CutoutShaders.ONE_TENTH)
                        .backfaceCulling(true)
                        .cardinalLightingMode(CardinalLightingMode.CHUNK)
                        .mipmap(false)
                        .build()));
    }

    private static boolean wood(FluidPipeBlock pipe) {
        return pipe.material.hasProperty(PropertyKey.WOOD);
    }

    /** GT {@code FluidPipeType#createPipeModel}. */
    private static ResourceLocation texture(FluidPipeType type, boolean wood, boolean end) {
        String name;
        if (end) {
            name = "pipe_" + type.name + "_in";
        } else {
            name = type.channels == 9 ? "pipe_non_side" : type.channels == 4 ? "pipe_quad_side" : "pipe_side";
        }
        return ResourceLocation.fromNamespaceAndPath("gtceu",
                "textures/block/pipe/" + name + (wood ? "_wood" : "") + ".png");
    }

    private static final class Mesh implements QuadMesh {

        private static final Vector4fc SIDE_SPHERE = new Vector4f(0, 0, 0.5f, 0.87f);
        private static final Vector4fc CAP_SPHERE = new Vector4f(0, 0, 0, 0.71f);

        /** Per vertex: x y z u v nx ny nz. */
        private final float[] v;
        private final boolean cap;

        Mesh(float thickness, boolean cap) {
            this.cap = cap;
            float lo = (1 - thickness) / 2, hi = lo + thickness;
            v = cap ? new float[] {
                    -.5f, -.5f, 0, lo, hi, 0, 0, -1,
                    -.5f, .5f, 0, lo, lo, 0, 0, -1,
                    .5f, .5f, 0, hi, lo, 0, 0, -1,
                    .5f, -.5f, 0, hi, hi, 0, 0, -1,
            } : new float[] {
                    .5f, -.5f, 0, 0, hi, 1, 0, 0,
                    .5f, .5f, 0, 0, lo, 1, 0, 0,
                    .5f, .5f, 1, 1, lo, 1, 0, 0,
                    .5f, -.5f, 1, 1, hi, 1, 0, 0,

                    -.5f, -.5f, 0, 1, hi, -1, 0, 0,
                    -.5f, -.5f, 1, 0, hi, -1, 0, 0,
                    -.5f, .5f, 1, 0, lo, -1, 0, 0,
                    -.5f, .5f, 0, 1, lo, -1, 0, 0,

                    -.5f, .5f, 0, 0, lo, 0, 1, 0,
                    -.5f, .5f, 1, 1, lo, 0, 1, 0,
                    .5f, .5f, 1, 1, hi, 0, 1, 0,
                    .5f, .5f, 0, 0, hi, 0, 1, 0,

                    -.5f, -.5f, 0, 0, hi, 0, -1, 0,
                    .5f, -.5f, 0, 0, lo, 0, -1, 0,
                    .5f, -.5f, 1, 1, lo, 0, -1, 0,
                    -.5f, -.5f, 1, 1, hi, 0, -1, 0,
            };
        }

        @Override
        public int vertexCount() {
            return v.length / 8;
        }

        @Override
        public void write(MutableVertexList dst) {
            for (int i = 0; i < vertexCount(); i++) {
                int b = i * 8;
                dst.x(i, v[b]);
                dst.y(i, v[b + 1]);
                dst.z(i, v[b + 2]);
                dst.r(i, 1);
                dst.g(i, 1);
                dst.b(i, 1);
                dst.a(i, 1);
                dst.u(i, v[b + 3]);
                dst.v(i, v[b + 4]);
                dst.overlay(i, 0);
                dst.light(i, 0);
                dst.normalX(i, v[b + 5]);
                dst.normalY(i, v[b + 6]);
                dst.normalZ(i, v[b + 7]);
            }
        }

        @Override
        public Vector4fc boundingSphere() {
            return cap ? CAP_SPHERE : SIDE_SPHERE;
        }
    }
}
