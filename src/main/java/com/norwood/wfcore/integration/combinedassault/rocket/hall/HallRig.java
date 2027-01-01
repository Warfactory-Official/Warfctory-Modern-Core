package com.norwood.wfcore.integration.combinedassault.rocket.hall;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Geometry shared by {@link HallBuild} and the renderer. */
final class HallRig {

    /** The synced state: {@code load} = entity id of what is or is about to be carried, 0 none; {@code top} = stored top. */
    record View(String group, int step, int tick, boolean back, Vec3 off, int load, String top) {

        CompoundTag tag() {
            CompoundTag tag = new CompoundTag();
            tag.putString("group", group);
            tag.putInt("step", step);
            tag.putInt("tick", tick);
            tag.putBoolean("back", back);
            tag.putDouble("x", off.x);
            tag.putDouble("y", off.y);
            tag.putDouble("z", off.z);
            tag.putInt("load", load);
            tag.putString("top", top);
            return tag;
        }

        static View of(CompoundTag tag) {
            return new View(tag.getString("group"), tag.getInt("step"), tag.getInt("tick"), tag.getBoolean("back"),
                    new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z")), tag.getInt("load"), tag.getString("top"));
        }
    }

    /** Level at tilt 0, lying along {@code nose} at 1. */
    static Quaternionf frameTurn(float tilt, Vec3 nose) {
        return new Quaternionf().slerp(new Quaternionf().rotationTo(0, 0, -1, (float) nose.x, (float) nose.y, (float) nose.z), tilt);
    }

    /** Eye of a lifting frame from the load's axis. */
    static Vec3 eye(float tilt, Vec3 nose) {
        Vector3f eye = frameTurn(tilt, nose).transform(new Vector3f(0, (float) HallProgram.BUILD.eye, 0));
        return new Vec3(eye.x, eye.y, eye.z);
    }

    static Vec3 frameOrigin(Vec3 hook, float tilt, Vec3 nose) {
        return hook.subtract(eye(tilt, nose)).add(0, -HallProgram.BUILD.eyeHook, 0);
    }
}
