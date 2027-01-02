package com.norwood.wfcore.client.render.assembly;

import net.minecraft.util.Mth;

import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.wf.combinedassault.render.gem.AircraftAssembly;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Overhead bridges of an aircraft assembler; geometry of tools/aircraft_hall_models.py. Axes: floor's middle at 0, z along
 * the hall.
 *
 * @param floor under the parts carts
 * @param size  of the arms, 1 = as in {@link AssemblyRig}
 */
record AircraftHall(AircraftAssembly.Shop shop, float floor, MachineModel rails, MachineModel bridge, MachineModel cart, AssemblyRig.Kit kit, float size) {

    /** As in {@link AssemblyRig}. */
    private static final float UPPER = 3.0F;
    private static final float FORE = 2.7F;
    private static final float TROLLEY = 0.98F;
    private static final float MAGNET = 0.48F;
    private static final float PLATE = 0.62F;

    static final AircraftHall HEAVY = hall(13.6F, 7, 13.5F, 9, 2, 13, 2, 0.3F, "heavy", AssemblyRig.TITANIUM.feeder(), AssemblyRig.TITANIUM, 1);
    static final AircraftHall HELICOPTER = hall(5.2F, 6.9F, 4, 4, 1, 2.4F, 0, 1.3F, "heli", AssemblyRig.TITANIUM.cart(), AssemblyRig.TITANIUM, 1);
    static final AircraftHall LIGHT = hall(3, 5, 5.7F, 4.8F, 1, 2.2F, 0, 1.3F, "light", AssemblyRig.STEEL.cart(), AssemblyRig.STEEL, 0.55F);

    /** {@link #LIGHT}'s arms on {@link #HELICOPTER}'s bridge. */
    static AircraftHall light(float rails, float half) {
        AircraftAssembly.Shop of = LIGHT.shop, wide = HELICOPTER.shop;
        return new AircraftHall(new AircraftAssembly.Shop(new Vector3f(wide.lo().x, of.lo().y, -half), new Vector3f(wide.hi().x, rails, half), -half, half,
                of.bridges(), of.mouth(), of.reach(), of.tool(), of.hang(), of.hook(), false), LIGHT.floor, HELICOPTER.rails, HELICOPTER.bridge, LIGHT.cart, LIGHT.kit,
                LIGHT.size);
    }

    private static final float FOOT = 0.5F;
    /** Share of the drop the inner tube takes. */
    private static final float RAM = 0.5F;

    /** Class load declares the models. */
    static void init() {}

    private static AircraftHall hall(float side, float rails, float half, float carts, int bridges, float mouth, float floor, float tray,
                                     String name, MachineModel cart, AssemblyRig.Kit kit, float size) {
        return new AircraftHall(new AircraftAssembly.Shop(new Vector3f(-side, floor + tray, -half), new Vector3f(side, rails, half), -carts, carts,
                bridges, mouth, AssemblyRig.REACH * size, AssemblyRig.TOOL * size, PLATE + AssemblyRig.SHOULDER * size, AssemblyRig.HOOK_TOP, false), floor, AssemblyRig.model("aircraft_rails_" + name),
                AssemblyRig.model("aircraft_bridge_" + name), cart, kit, size);
    }

    void rails(Matrix4f pose, int light) {
        AssemblyRig.draw(rails, pose, light, (name, m) -> m.translation(0, shop.hi().y, 0));
    }

    void bridge(Matrix4f pose, AircraftAssembly.Bridge of, float[] wheel, int light) {
        girder(pose, of.z(), light);
        hoist(pose, of.z(), of.hook(), light);
        arms(pose, of, wheel, light);
        for (float rail : new float[]{shop.hi().x, shop.lo().x}) {
            AssemblyRig.draw(cart, pose, light, (name, m) -> m.translation(rail, floor, of.cart()));
        }
    }

    void girder(Matrix4f pose, float z, int light) {
        AssemblyRig.draw(bridge, pose, light, (name, m) -> {
            if (name.equals("bridge")) {
                m.translation(0, shop.hi().y, z);
            } else {
                m.scaling(0);
            }
        });
    }

    /** @param at the magnet's face */
    void hoist(Matrix4f pose, float z, Vector3f at, int light) {
        float top = shop.hi().y, hook = Math.min(at.y, top - AssemblyRig.HOOK_TOP);
        AssemblyRig.draw(bridge, pose, light, (name, m) -> {
            switch (name) {
                case "trolley" -> m.translation(at.x, top, z);
                case "cable" -> m.translation(at.x, hook + MAGNET, z)
                        .scale(1, top - TROLLEY - hook - MAGNET, 1);
                case "magnet" -> m.translation(at.x, hook, z);
                default -> m.scaling(0);
            }
        });
    }

    void arms(Matrix4f pose, AircraftAssembly.Bridge of, float[] wheel, int light) {
        float top = shop.hi().y;
        for (int side = 0; side < 2; side++) {
            AircraftAssembly.Arm arm = of.arms()[side];
            float x = arm.shoulder().x, plate = arm.shoulder().y + AssemblyRig.SHOULDER * size, drop = Math.max(0, top - PLATE - plate);
            AssemblyRig.draw(bridge, pose, light, (name, m) -> {
                switch (name) {
                    case "carriage" -> m.translation(x, top, of.z());
                    case "mast" -> m.translation(x, plate + drop * RAM, of.z()).scale(1, drop * (1 - RAM), 1);
                    case "ram" -> m.translation(x, plate, of.z()).scale(1, drop * RAM, 1);
                    default -> m.scaling(0);
                }
            });
            arm(pose, arm, wheel[side], light);
        }
    }

    /** {@link AssemblyRig#arm} upside down, elbow up. */
    private void arm(Matrix4f pose, AircraftAssembly.Arm arm, float turn, int light) {
        Matrix4f over = new Matrix4f().translation(arm.shoulder()).rotateZ(Mth.PI).scale(size);
        Vector3f to = over.invert(new Matrix4f()).transformPosition(new Vector3f(arm.at()).fma(shop.tool(), arm.normal()));
        float yaw = (float) Math.atan2(to.x, to.z), d = Mth.clamp(to.length(), 0.6F, AssemblyRig.REACH);
        float aim = (float) Math.atan2(Math.hypot(to.x, to.z), to.y);
        float upper = aim + bend(UPPER, d, FORE), fore = aim - bend(FORE, d, UPPER);
        Matrix4f column = over.rotateY(yaw, new Matrix4f());
        Matrix4f first = new Matrix4f(column).rotateX(upper);
        Matrix4f second = new Matrix4f(column).translate(0, UPPER * Mth.cos(upper), UPPER * Mth.sin(upper)).rotateX(fore);
        Vector3f down = new Vector3f(arm.normal()).negate();
        Vector3f right = column.transformDirection(new Vector3f(1, 0, 0));
        right.fma(-right.dot(down), down).normalize();
        Vector3f out = new Vector3f(right).cross(down);
        Vector3f joint = second.transformPosition(new Vector3f(0, FORE, 0));
        Matrix4f head = new Matrix4f(right.x, right.y, right.z, 0, down.x, down.y, down.z, 0, out.x, out.y, out.z, 0,
                joint.x, joint.y, joint.z, 1).scale(size).rotateX(-turn);
        AssemblyRig.draw(kit.arm(), pose, light, (name, m) -> {
            switch (name) {
                case "base" -> m.set(over).translate(0, -AssemblyRig.SHOULDER, 0);
                case "column" -> m.set(column);
                case "upper" -> m.set(first);
                case "fore" -> m.set(second);
                default -> m.set(head);
            }
        });
    }

    /** Angle at the joint between {@code own} and the line {@code d} to the far end of {@code other}. */
    private static float bend(float own, float d, float other) {
        return (float) Math.acos(Mth.clamp((own * own + d * d - other * other) / (2 * own * d), -1, 1));
    }

    static void jack(MachineModel model, Matrix4f pose, Vector3f top, float up, int light) {
        float head = Math.max(0.02F, top.y * up);
        AssemblyRig.draw(model, pose, light, (name, m) -> {
            switch (name) {
                case "foot" -> m.translation(top.x, Math.min(0, head - FOOT), top.z);
                case "post" -> m.translation(top.x, 0, top.z).scale(1, head, 1);
                default -> m.translation(top.x, head, top.z);
            }
        });
    }
}
