package com.norwood.wfcore.client.render.assembly;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.WFClientEvents;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.wf.combinedassault.render.gem.VehicleAssembly;
import com.wf.combinedassault.render.gem.VehicleAssembly.Work;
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
import org.joml.Vector3f;

import java.util.function.BiConsumer;

/** Robot arm, crane and stands; geometry of tools/assembly_line_models.py. Coordinates: world axes, bed centre at 0. */
public final class AssemblyRig {

    /** Machinery in the colours of the casings around it. */
    record Kit(MachineModel arm, MachineModel stand, MachineModel feeder, MachineModel jack, MachineModel cart) {

        private static Kit of(String casing) {
            return new Kit(model("assembly_arm_" + casing), model("assembly_stand_" + casing), model("assembly_feeder_" + casing),
                    model("aircraft_jack_" + casing), model("aircraft_cart_" + casing));
        }
    }

    static final Kit STEEL = Kit.of("steel");
    static final Kit TITANIUM = Kit.of("titanium");

    /**
     * Where a factory's machinery stands: tunnel axes (z along it), blocks from the bed's centre and top. {@code x},
     * {@code z}: quarter, 1 or -1.
     */
    interface Layout {

        /** Arm's foot. */
        Vector3f base(float x, float z);

        /** The foot slides this far from {@link #base}, to wherever its tool needs it. */
        default Vector3f travel(float x, float z) {
            return new Vector3f();
        }

        Vector3f feeder(float x, float z);

        /** Idle tool. */
        Vector3f rest(float x, float z);

        float runway();

        float runwayHalf();

        MachineModel crane();

        Kit kit();

        default VehicleAssembly.Scheme scheme() {
            return VehicleAssembly.STANDARD;
        }

        /**
         * Machinery of its own.
         *
         * @param build null = idle
         * @param at    its progress
         * @param bases per lane, the arm's foot as drawn
         */
        default void draw(Matrix4f pose, Matrix4f tunnel, @Nullable VehicleAssembly build, float at, Vector3f[] bases, int light) {}

        /** What holds the first parts, up to {@code top}; {@code up} 0 = out of the way. */
        default void hold(Matrix4f pose, Vector3f top, float up, int light) {
            stand(kit().stand(), pose, top, up, light);
        }
    }

    record Bed(float side, float along, float feederSide, float feederAlong, float runway, float runwayHalf, MachineModel crane,
               Kit kit)
            implements Layout {

        @Override
        public Vector3f base(float x, float z) {
            return new Vector3f(x * side, 0, z * along);
        }

        @Override
        public Vector3f feeder(float x, float z) {
            return new Vector3f(x * feederSide, FEEDER_FLOOR, z * feederAlong);
        }

        @Override
        public Vector3f rest(float x, float z) {
            return new Vector3f(x * (side - 1.7F), 3.3F, z * along);
        }
    }

    static final Layout LIGHT = new Bed(4.5F, 2.5F, 5.0F, 1.0F, 6.6F, 5.5F, model("assembly_crane_light"), STEEL);
    static final Layout TANK = new Bed(4.5F, 4.0F, 4.0F, 3.0F, 5.0F, 7.0F, model("assembly_crane_tank"), TITANIUM);

    /** Wheeled, tracked. */
    static final Vector3f[] ENGINE_SIZE = {new Vector3f(0.91F, 0.92F, 1.42F), new Vector3f(1.47F, 0.87F, 1.87F)};

    static final float SHOULDER = 1.15F;
    /** Casing layer the feeders sit on, above the bed. */
    static final float FEEDER_FLOOR = 1;
    private static final float UPPER = 3.0F;
    private static final float FORE = 2.7F;
    static final float REACH = UPPER + FORE - 0.02F;
    /** Between two tools on the head. */
    static final float TOOLS = Mth.HALF_PI;

    /** Head's turn for the work; {@code now} where it keeps the tool it has. */
    static float turn(Work work, float now) {
        return switch (work) {
            case MOVE -> now;
            case CARRY -> 0;
            case WELD -> TOOLS;
            case SPRAY -> 2 * TOOLS;
            case BOLT -> -TOOLS;
        };
    }
    static final float TOOL = 0.65F;
    private static final float TROLLEY = 0.98F;
    private static final float MAGNET = 0.48F;
    /** Magnet's underside at its highest, below the runway. */
    static final float HOOK_TOP = TROLLEY + MAGNET + 0.05F;

    private AssemblyRig() {}

    static MachineModel model(String name) {
        return new MachineModel(WFCore.id("model/" + name + ".glb"));
    }

    /** Class load declares the models. */
    static void init() {}

    /**
     * @param model nodes and proportions of {@code arm()} in tools/assembly_line_models.py
     * @param turn  tool wheel, radians: a third a tool
     */
    public static void arm(MachineModel model, Matrix4f pose, Vector3f base, Vector3f at, Vector3f normal, float turn, int light) {
        Vector3f shoulder = new Vector3f(base).add(0, SHOULDER, 0);
        Vector3f wrist = new Vector3f(at).fma(TOOL, normal);
        Vector3f to = new Vector3f(wrist).sub(shoulder);
        float flat = (float) Math.hypot(to.x, to.z);
        float yaw = (float) Math.atan2(to.x, to.z);
        float d = Mth.clamp(to.length(), 0.6F, REACH);
        float aim = (float) Math.atan2(flat, to.y);
        float upper = aim - (float) Math.acos((UPPER * UPPER + d * d - FORE * FORE) / (2 * UPPER * d));
        float fore = aim + (float) Math.acos((FORE * FORE + d * d - UPPER * UPPER) / (2 * FORE * d));

        Matrix4f column = new Matrix4f().translation(shoulder).rotateY(yaw);
        Matrix4f first = new Matrix4f(column).rotateX(upper);
        Matrix4f second = new Matrix4f(column)
                .translate(0, UPPER * Mth.cos(upper), UPPER * Mth.sin(upper)).rotateX(fore);
        Vector3f down = new Vector3f(normal).negate();
        Vector3f right = new Vector3f(Mth.cos(yaw), 0, -Mth.sin(yaw));
        right.fma(-right.dot(down), down).normalize();
        Vector3f out = new Vector3f(right).cross(down);
        Vector3f joint = second.transformPosition(new Vector3f(0, FORE, 0));
        Matrix4f head = new Matrix4f(right.x, right.y, right.z, 0, down.x, down.y, down.z, 0, out.x, out.y, out.z, 0,
                joint.x, joint.y, joint.z, 1).rotateX(-turn);
        draw(model, pose, light, (name, m) -> {
            switch (name) {
                case "base" -> m.translation(base);
                case "column" -> m.set(column);
                case "upper" -> m.set(first);
                case "fore" -> m.set(second);
                default -> m.set(head);
            }
        });
    }

    /** @param x across, {@code z} along the tunnel, {@code y} the magnet's underside; {@code tunnel}: crane -> world axes */
    static void crane(Matrix4f pose, Layout layout, Matrix4f tunnel, float x, float y, float z, int light) {
        float top = layout.runway() - TROLLEY;
        float hook = Math.min(y, layout.runway() - HOOK_TOP);
        draw(layout.crane(), pose, light, (name, m) -> {
            m.set(tunnel);
            switch (name) {
                case "bridge" -> m.translate(0, layout.runway(), z);
                case "trolley" -> m.translate(x, layout.runway(), z);
                case "cable" -> m.translate(x, hook + MAGNET, z).scale(1, top - hook - MAGNET, 1);
                case "magnet" -> m.translate(x, hook, z);
                default -> m.translate(0, layout.runway(), 0);
            }
        });
    }

    static void engine(Matrix4f pose, Matrix4f at, boolean tracked, int light) {
        draw(tracked ? WFClientEvents.ENGINE_TANK_MODEL : WFClientEvents.ENGINE_MODEL, pose, light, (name, m) -> m.set(at));
    }

    /** @param up 0 = sunk into the bed */
    static void stand(MachineModel model, Matrix4f pose, Vector3f top, float up, int light) {
        draw(model, pose, light, (name, m) -> m.translation(top.x,
                name.equals("foot") ? (up - 1) * 0.3F : top.y - (1 - up) * (top.y + 0.1F), top.z));
    }

    static void feeder(MachineModel model, Matrix4f pose, Vector3f at, int light) {
        draw(model, pose, light, (name, m) -> m.translation(at));
    }

    static void draw(MachineModel asset, Matrix4f pose, int light, BiConsumer<String, Matrix4f> place) {
        GemRenderGltfModel model = asset.model();
        if (model == null) {
            return;
        }
        Matrix4f[] palette = model.newPalette();
        NodeTable nodes = model.layout().nodeTable();
        for (int slot = 0; slot < palette.length; slot++) {
            place.accept(nodes.nodeName(slot), palette[slot].identity());
        }
        DirectRenderer.submitPalette(model, palette, null, new Matrix4f(pose), light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF,
                DirectPass.LEVEL, VariantUv.NONE, TextureSlots.NONE, DrawLook.BODY, Paint.NONE, model.paintReference(), null);
    }
}
