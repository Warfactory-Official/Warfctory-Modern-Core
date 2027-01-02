package com.norwood.wfcore.client.render.assembly;

import net.minecraft.util.Mth;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.common.machine.MissileBuildingStructure;
import com.wf.combinedassault.render.gem.AircraftAssembly;
import com.wf.combinedassault.render.gem.VehicleAssembly.Work;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The missile hall's two cranes, one with arms and one with a magnet, and its stands. CA present only. */
final class MissileCrane {

    private static final float HALF = MissileBuildingStructure.LENGTH / 2F;
    /** {@link AircraftHall}'s axes in the hall: its floor's middle. */
    private static final Vector3f FLOOR = new Vector3f(MissileBuildingStructure.WIDTH / 2F, 1, HALF);
    private static final AircraftHall MACHINERY = AircraftHall.light(MissilePlan.RAILS - FLOOR.y, HALF);
    /** Lengths of rail, and of one as modelled. */
    private static final int RAILS = 3;
    private static final float RAIL = 9;
    /** TODO prototype: the gripper only. */
    private static final float[] GRIPPER = new float[2];

    private static final MachineModel TALL = stand("nose"), LOW = stand("booster");

    private MissileCrane() {}

    private static MachineModel stand(String name) {
        return new MachineModel(WFCore.id("model/hall_stand_" + name + ".glb"));
    }

    /** Class load declares the models. */
    static void init() {}

    /** @param build null = at rest */
    static AircraftAssembly.Bridge at(@Nullable MissilePlan build, float progress) {
        if (build == null) {
            AircraftAssembly.Arm[] arms = new AircraftAssembly.Arm[2];
            for (int side = 0; side < 2; side++) {
                arms[side] = arm(MissilePlan.resting(side));
            }
            return bridge(MissilePlan.PARK, arms);
        }
        MissilePlan.Crane crane = build.crane(progress);
        return bridge(crane.z(), arm(crane.arms()[0]), arm(crane.arms()[1]));
    }

    private static AircraftAssembly.Bridge bridge(float z, AircraftAssembly.Arm... arms) {
        float along = z - FLOOR.z;
        return new AircraftAssembly.Bridge(along, along - MissilePlan.AHEAD, arms, new Vector3f(0, MACHINERY.shop().hi().y - AssemblyRig.HOOK_TOP, along), false);
    }

    private static AircraftAssembly.Arm arm(MissilePlan.Tool tool) {
        return new AircraftAssembly.Arm(new Vector3f(tool.shoulder()).sub(FLOOR), new Vector3f(tool.at()).sub(FLOOR), tool.normal(), Work.MOVE);
    }

    /** @param hall hall coordinates -> pass space */
    static void draw(Matrix4f hall, AircraftAssembly.Bridge bridge, MissileHoist hoist, int light) {
        Matrix4f pose = new Matrix4f(hall).translate(FLOOR);
        float length = 2 * HALF / RAILS;
        for (int i = 0; i < RAILS; i++) {
            MACHINERY.rails(new Matrix4f(pose).translate(0, 0, (i - (RAILS - 1) / 2F) * length).scale(1, 1, length / RAIL), light);
        }
        MACHINERY.girder(pose, bridge.z(), light);
        MACHINERY.arms(pose, bridge, GRIPPER, light);
        Vector3f magnet = new Vector3f(hoist.magnet()).sub(FLOOR);
        MACHINERY.girder(pose, magnet.z, light);
        MACHINERY.hoist(pose, magnet.z, magnet, light);
        for (int side = 0; side < 2; side++) {
            float x = MissilePlan.CART_X[side], y = MissilePlan.CART_FLOOR[side];
            AssemblyRig.draw(MACHINERY.cart(), hall, light, (name, m) -> m.translation(x, y, bridge.cart() + FLOOR.z).scale(MissilePlan.CART));
        }
    }

    /** @param hall hall coordinates -> pass space */
    static void draw(Matrix4f hall, MissileStand stand, int light) {
        AssemblyRig.draw(stand.tall() ? TALL : LOW, hall, light, (name, m) -> {
            m.translation(stand.x(), MissileStand.FLOOR, stand.z()).scale(stand.size());
            switch (name) {
                case "saddle" -> m.translate(0, stand.saddle(), 0);
                case "pad_l" -> m.translate(-stand.spread(), stand.saddle() + MissileStand.PAD, 0).rotateZ(MissileStand.LEAN - stand.lean());
                case "pad_r" -> m.translate(stand.spread(), stand.saddle() + MissileStand.PAD, 0).rotateZ(stand.lean() - MissileStand.LEAN);
                default -> {}
            }
        });
    }

    /** 1 .. 0 over {@code left} ticks of {@code of}. */
    static float away(float left, int of) {
        float s = Mth.clamp(left / of, 0, 1);
        return s * s * (3 - 2 * s);
    }
}
