package com.norwood.wfcore.client.render.assembly;

import net.minecraft.util.Mth;

import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.wf.combinedassault.render.gem.VehicleAssembly;
import com.wf.combinedassault.render.gem.VehicleAssembly.Stage;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/** Arms on masts, hull on a boom from the rear wall; geometry of tools/walker_gantry_models.py. */
final class WalkerGantry implements AssemblyRig.Layout {

    static final WalkerGantry INSTANCE = new WalkerGantry();

    private static final MachineModel MAST = AssemblyRig.model("walker_mast");
    private static final MachineModel CRADLE = AssemblyRig.model("walker_cradle");
    private static final MachineModel CRANE = AssemblyRig.model("walker_crane");

    private static final float MAST_X = 5.5F;
    private static final float ARM_X = 4.72F;
    private static final float ARM_Z = 2.5F;
    private static final float SHELF_LOW = 0.1F;
    private static final float SHELF_HIGH = 6.5F;

    private static final float WALL = -5.5F;
    private static final float OUTER = 0.5F;
    private static final float INNER = 2.75F;
    /** Boom drawn back: outer tube, saddle; saddle's height. */
    private static final float OUTER_IN = -6.5F;
    private static final float SADDLE_IN = -3.3F;
    private static final float SADDLE_LOW = 1.6F;
    private static final float SADDLE_HALF = 0.62F;
    /** Jaws grip a hull with ends between these distances from the saddle's middle, else lie under it. */
    private static final float JAW_NEAR = 0.3F;
    private static final float JAW_FAR = 1.1F;
    private static final float JAW_TOP = 0.36F;

    /** Progress at which the boom is under the hull, the jaws are shut, the jaws open. */
    private static final float READY = 0.02F;
    private static final float SHUT = 0.05F;
    private static final float RELEASE = 0.97F;
    private static final float DIP = 0.1F;

    /** Under the hull, its front and rear bottom edges: wishes far below => the lowest skin wins over one further out. */
    private static final VehicleAssembly.Scheme SCHEME = new VehicleAssembly.Scheme(VehicleAssembly.Scheme.stages(
            Stage.CHASSIS, 0.16F, Stage.LEGS, 0.24F, Stage.ENGINE, 0.07F, Stage.INTERIOR, 0.08F, Stage.BODY, 0.2F,
            Stage.OPENING, 0.05F, Stage.ARMAMENT, 0.08F, Stage.PAINT, 0.13F),
            List.of(new Vector3f(0.5F, 0, 0.5F), new Vector3f(0.5F, -0.5F, 1), new Vector3f(0.5F, -0.5F, 0)), true, true,
            progress -> new Vector3f(0, -DIP * Mth.sin(Mth.PI * Mth.clamp((released(progress) - 0.1F) / 0.8F, 0, 1)), 0));

    private WalkerGantry() {}

    /** Class load declares the models. */
    static void init() {}

    @Override
    public Vector3f base(float x, float z) {
        return new Vector3f(x * ARM_X, SHELF_LOW, z * ARM_Z);
    }

    @Override
    public Vector3f travel(float x, float z) {
        return new Vector3f(0, SHELF_HIGH - SHELF_LOW, 0);
    }

    @Override
    public Vector3f feeder(float x, float z) {
        return new Vector3f(x * 4.6F, 0, z * 0.7F);
    }

    @Override
    public Vector3f rest(float x, float z) {
        return new Vector3f(x * 3.2F, 3.2F, z * ARM_Z);
    }

    @Override
    public float runway() {
        return 10;
    }

    @Override
    public float runwayHalf() {
        return 5.2F;
    }

    @Override
    public MachineModel crane() {
        return CRANE;
    }

    @Override
    public AssemblyRig.Kit kit() {
        return AssemblyRig.STEEL;
    }

    @Override
    public VehicleAssembly.Scheme scheme() {
        return SCHEME;
    }

    @Override
    public void hold(Matrix4f pose, Vector3f top, float up, int light) {}

    private static float released(float progress) {
        return (progress - RELEASE) / (1 - RELEASE);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    @Override
    public void draw(Matrix4f pose, Matrix4f tunnel, @Nullable VehicleAssembly build, float at, Vector3f[] bases, int light) {
        Matrix4f into = tunnel.invert(new Matrix4f());
        for (Vector3f base : bases) {
            Vector3f foot = into.transformPosition(new Vector3f(base));
            float side = Math.signum(foot.x);
            AssemblyRig.draw(MAST, pose, light, (name, m) -> m.set(tunnel)
                    .translate(side * MAST_X, name.equals("sled") ? foot.y : 0, foot.z).rotateY(-side * Mth.HALF_PI));
        }

        float height = SADDLE_LOW, saddle = SADDLE_IN, outer = OUTER_IN, open = 1, front = SADDLE_HALF, rear = SADDLE_HALF, grip = 0;
        if (build != null) {
            Vector3f[] held = build.stands().stream().map(into::transformPosition).toArray(Vector3f[]::new);
            float middle = (held[1].z + held[2].z) * 0.5F, half = (held[1].z - held[2].z) * 0.5F;
            if (half > JAW_NEAR && half < JAW_FAR) {
                front = rear = half;
                grip = 1;
            }
            float r = released(at), out = ease(at / READY) * (1 - ease((r - 0.4F) / 0.4F));
            open = 1 - ease((at - READY) / (SHUT - READY)) + ease(r / 0.2F);
            height = Mth.lerp(ease(at / READY) * (1 - ease((r - 0.6F) / 0.4F)), SADDLE_LOW,
                    held[0].y - 0.35F * ease((r - 0.1F) / 0.3F));
            saddle = Mth.lerp(out, SADDLE_IN, middle);
            outer = Mth.lerp(out, OUTER_IN, WALL + OUTER);
        }
        float y = height, z = saddle, tube = outer, gap = 0.12F * open;
        float jaw = y - Mth.lerp(grip, JAW_TOP, 0.35F * open), ahead = z + front + gap, behind = z - rear - gap;
        AssemblyRig.draw(CRADLE, pose, light, (name, m) -> {
            m.set(tunnel);
            switch (name) {
                case "rail" -> m.translate(0, 0, WALL);
                case "sled" -> m.translate(0, y, WALL);
                case "outer" -> m.translate(0, y, tube);
                case "inner" -> m.translate(0, y, z - INNER);
                case "saddle" -> m.translate(0, y, z);
                case "jaw_front" -> m.translate(0, jaw, ahead);
                default -> m.translate(0, jaw, behind).rotateY(Mth.PI);
            }
        });
    }
}
