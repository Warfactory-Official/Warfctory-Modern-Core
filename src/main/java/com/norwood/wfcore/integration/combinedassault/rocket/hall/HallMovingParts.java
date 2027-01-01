package com.norwood.wfcore.integration.combinedassault.rocket.hall;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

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

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.function.BiFunction;

/** A hall model posed node by node in hall coordinates, one draw. */
final class HallMovingParts {

    private static final float WHEEL = 1 / 0.235F, DRUM = 1 / 0.376F;
    private static final float TROLLEY_HEIGHT = 14.0625F;
    private static final float YOKE = 16.85F / 16;

    private static final MachineModel CRANE = asset("crane"), FRAME = asset("lift_frame");
    private static final MachineModel[] STANDS = {asset("stand_booster"), asset("stand_upper"), asset("stand_nose")};
    private static final float PAD_SPREAD = (float) Math.sin(Math.toRadians(35));

    private static MachineModel asset(String name) {
        return new MachineModel(WFCore.id("model/hall_" + name + ".glb"));
    }

    private static void draw(MachineModel asset, Matrix4f hall, int light, BiFunction<String, Vector3f, Matrix4f> place) {
        GemRenderGltfModel model = asset.model();
        if (model == null) {
            return;
        }
        Matrix4f[] palette = model.restPalette();
        NodeTable nodes = model.layout().nodeTable();
        for (int slot = 0; slot < nodes.nodeCount(); slot++) {
            Matrix4f posed = place.apply(nodes.nodeName(slot), palette[slot].getTranslation(new Vector3f()));
            if (posed == null) {
                palette[slot].zero().m33(1);
            } else {
                palette[slot].set(posed);
            }
        }
        DirectRenderer.submitPalette(model, palette, null, hall, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, DirectPass.LEVEL,
                VariantUv.NONE, TextureSlots.NONE, DrawLook.BODY, Paint.NONE, model.paintReference(), null);
    }

    private static Matrix4f at(double x, double y, double z) {
        return new Matrix4f().translation((float) x, (float) y, (float) z);
    }

    /** @param sling null = bare hook block */
    static void crane(Matrix4f hall, int light, Vec3 hook, @Nullable HallProgram.Rig sling) {
        float x = (float) hook.x, y = (float) hook.y, z = (float) hook.z;
        draw(CRANE, hall, light, (name, rest) -> {
            if (name.equals("girder")) {
                return at(0, 0, z);
            }
            if (name.startsWith("truck")) {
                return at(rest.x, rest.y, rest.z + z);
            }
            if (name.startsWith("wheel")) {
                return at(rest.x, rest.y, rest.z + z).rotateX(z * WHEEL);
            }
            return switch (name) {
                case "trolley" -> at(x, TROLLEY_HEIGHT, z);
                case "drum" -> at(x, TROLLEY_HEIGHT - 0.125F, z).rotateX(y * DRUM);
                case "cable_0" -> at(x - 0.375F, TROLLEY_HEIGHT - 0.5F, z).scale(1, TROLLEY_HEIGHT - 0.5F - y, 1);
                case "cable_1" -> at(x + 0.375F, TROLLEY_HEIGHT - 0.5F, z).scale(1, TROLLEY_HEIGHT - 0.5F - y, 1);
                case "hook" -> at(x, y, z);
                default -> sling == null ? null : slung(name, x, y - 1.875F, z, sling);
            };
        });
    }

    @Nullable
    private static Matrix4f slung(String name, float x, float top, float z, HallProgram.Rig sling) {
        if (name.equals("bridle")) {
            return at(x, top + 1.875F, z);
        }
        if (name.equals("spreader")) {
            return at(x, top, z);
        }
        String[] part = name.split("_");
        if (part.length != 3) {
            return null;
        }
        boolean first = part[1].equals("0");
        int side = part[2].equals("l") ? -1 : 1;
        float radius = first ? sling.aRadius0() : sling.aRadius1(), drop = sling.aDrop(), along = z + (first ? -3 : 3);
        return switch (part[0]) {
            case "yoke" -> at(x + side * radius * YOKE, top - 0.15625F, along);
            case "strap" -> at(x + side * radius * YOKE, top - 0.28125F, along).scale(1, drop + 0.5F / 16, 1);
            case "sling" -> at(x + side * (radius + 0.2F), top - 0.3125F - drop, along)
                    .rotateY((float) Math.toRadians(90 * sling.aOpen()) * side * (first ? 1 : -1))
                    .translate(-side * 0.2F, 0, 0).scale(radius, radius, 1);
            default -> null;
        };
    }

    static void frame(Matrix4f hall, int light, String side, Vec3 origin, Quaternionf turn) {
        String node = side.equals("l") ? "left" : "right";
        draw(FRAME, hall, light, (name, rest) -> name.equals(node) ? at(origin.x, origin.y, origin.z).rotate(turn) : null);
    }

    static void stand(Matrix4f hall, int light, HallProgram.Stand stand, float floor) {
        int kind = switch (stand.kind()) {
            case "booster" -> 0;
            case "upper" -> 1;
            default -> 2;
        };
        float out = PAD_SPREAD * (stand.pads() - (kind == 1 ? 2.05F : 1.35F));
        draw(STANDS[kind], hall, light, (name, rest) -> {
            Matrix4f at = at(stand.x() + rest.x, floor + rest.y, stand.z() + rest.z);
            return switch (name) {
                case "saddle" -> at.translate(0, stand.saddle(), 0);
                case "pad_l" -> at.translate(-out, stand.saddle(), 0);
                case "pad_r" -> at.translate(out, stand.saddle(), 0);
                default -> at;
            };
        });
    }
}
