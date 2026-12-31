package com.norwood.wfcore.client.render.assembly;

import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.wf.combinedassault.render.gem.VehicleAssembly;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Arms on carriages along both edges of the bed; geometry of tools/assembly_line_models.py. */
final class DepotTracks implements AssemblyRig.Layout {

    static final DepotTracks INSTANCE = new DepotTracks();

    private static final MachineModel CRANE = AssemblyRig.model("assembly_crane_depot");
    private static final MachineModel TRACKS = AssemblyRig.model("assembly_tracks_depot");

    private static final float SIDE = 5;
    /** Carriage's top. */
    private static final float DECK = 0.3F;
    /** Arm nearest to the bed's middle and furthest from it. */
    private static final float NEAR = 2;
    private static final float FAR = 7.5F;

    private DepotTracks() {}

    /** Class load declares the models. */
    static void init() {}

    @Override
    public Vector3f base(float x, float z) {
        return new Vector3f(x * SIDE, DECK, z * NEAR);
    }

    @Override
    public Vector3f travel(float x, float z) {
        return new Vector3f(0, 0, z * (FAR - NEAR));
    }

    @Override
    public Vector3f feeder(float x, float z) {
        return new Vector3f(x * 6, AssemblyRig.FEEDER_FLOOR, z * 0.6F);
    }

    @Override
    public Vector3f rest(float x, float z) {
        return new Vector3f(x * 3.4F, 3.5F, z * 4);
    }

    @Override
    public float runway() {
        return 6;
    }

    @Override
    public float runwayHalf() {
        return 8.4F;
    }

    @Override
    public MachineModel crane() {
        return CRANE;
    }

    @Override
    public AssemblyRig.Kit kit() {
        return AssemblyRig.TITANIUM;
    }

    @Override
    public void draw(Matrix4f pose, Matrix4f tunnel, @Nullable VehicleAssembly build, float at, Vector3f[] bases, int light) {
        AssemblyRig.draw(TRACKS, pose, light, (name, m) -> {
            m.set(tunnel);
            if (!name.equals("rails")) {
                m.scale(0);
            }
        });
        Matrix4f into = tunnel.invert(new Matrix4f());
        for (Vector3f base : bases) {
            Vector3f foot = into.transformPosition(new Vector3f(base));
            AssemblyRig.draw(TRACKS, pose, light, (name, m) -> {
                m.set(tunnel).translate(foot.x, 0, foot.z);
                if (!name.equals("carriage")) {
                    m.scale(0);
                }
            });
        }
    }
}
