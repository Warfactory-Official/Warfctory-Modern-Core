package com.norwood.wfcore.client.render.assembly;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.common.machine.LightGroundVehicleFactoryMachine;
import com.wf.combinedassault.render.gem.AircraftAssembly;
import com.wf.combinedassault.render.gem.VehicleAssembly.Work;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Aircraft built under the bridges of a hall. */
final class HallLine extends AircraftLine {

    /** Ticks a tool swap starts ahead of its work; radians a tick. */
    private static final int SWAP = 8;
    private static final float WHEEL = 2 * AssemblyRig.TOOLS / SWAP;
    /** Ticks the machinery takes home from a build that ended or was called off. */
    private static final int HOMING = 50;
    /** Aircraft reach out of the hall's ends. */
    private static final double BEYOND = 7;

    private final AircraftHall hall;
    private final AABB bed;
    private final AircraftAssembly.Bridge[] idle;
    /** Machinery as the last build left it. */
    private AircraftAssembly.Bridge[] left;
    private int homing;
    private final float[][] wheel;
    private final float[][] wheelBefore;
    private final int[] lights;

    HallLine(LightGroundVehicleFactoryMachine machine, AircraftHall hall) {
        this(machine.getClearanceBox(), machine.getSpawnYaw(), hall);
    }

    private HallLine(AABB bed, float yaw, AircraftHall hall) {
        super(bed, new Vec3(bed.getCenter().x, bed.minY, bed.getCenter().z), yaw,
                bed.inflate(BEYOND, 0, BEYOND).setMaxY(bed.minY + Math.max(hall.shop().hi().y, bed.getYsize()) + 1));
        this.hall = hall;
        this.bed = bed;
        idle = AircraftAssembly.idle(hall.shop());
        left = idle;
        wheel = new float[idle.length][2];
        wheelBefore = new float[idle.length][2];
        lights = new int[idle.length];
    }

    @Override
    boolean fits(LightGroundVehicleFactoryMachine machine) {
        return bed.equals(machine.getClearanceBox()) && yaw == machine.getSpawnYaw();
    }

    @Override
    @Nullable AircraftAssembly open(ResourceLocation vehicle, ClientLevel level) {
        return AircraftAssembly.open(vehicle, level, origin, yaw, duration, hall.shop(), middle.subtract(origin).toVector3f());
    }

    @Override
    AssemblyRig.Kit kit() {
        return hall.kit();
    }

    @Override
    void home() {
        if (ready()) {
            left = build.bridges(shown / duration);
            homing = HOMING;
        }
    }

    @Override
    void tick(ClientLevel level, LightGroundVehicleFactoryMachine machine) {
        for (int b = 0; b < wheel.length; b++) {
            System.arraycopy(wheel[b], 0, wheelBefore[b], 0, 2);
            lights[b] = light(level, new Vector3f(0, 2.5F, idle[b].z()), new Vector3f(0, hall.shop().hi().y - 1.5F, idle[b].z()));
        }
        homing = Math.max(0, homing - 1);
        super.tick(level, machine);
    }

    @Override
    void work(ClientLevel level, boolean running) {
        AircraftAssembly.Bridge[] bridges = build.bridges(shown / duration);
        AircraftAssembly.Bridge[] ahead = build.bridges(Math.min(1, (shown + SWAP) / duration));
        for (int b = 0; b < bridges.length; b++) {
            for (int side = 0; side < 2; side++) {
                float tool = AssemblyRig.turn(ahead[b].arms()[side].work(), wheel[b][side]);
                wheel[b][side] += Mth.clamp(tool - wheel[b][side], -WHEEL, WHEEL);
                if (running) {
                    hear(b * 3 + side, bridges[b].arms()[side]);
                    if (bridges[b].arms()[side].work() == Work.WELD) {
                        weld(level, bridges[b].arms()[side]);
                    }
                }
            }
            if (running) {
                hear(b * 3 + 2, bridges[b]);
            }
        }
    }

    @Override
    void draw(Matrix4f view, Vec3 camera, float partial) {
        Matrix4f pose = at(view, camera, middle).mul(along);
        AircraftAssembly.Bridge[] bridges = idle;
        if (ready()) {
            float progress = Mth.lerp(partial, shownBefore, shown) / duration;
            drawBuild(view, camera, pose, progress);
            if (handover == 0) {
                bridges = build.bridges(progress);
            }
        }
        float away = homing == 0 ? 0 : Mth.clamp((homing - partial) / HOMING, 0, 1);
        away = away * away * (3 - 2 * away);
        hall.rails(pose, light);
        for (int b = 0; b < bridges.length; b++) {
            float[] turn = {Mth.lerp(partial, wheelBefore[b][0], wheel[b][0]), Mth.lerp(partial, wheelBefore[b][1], wheel[b][1])};
            hall.bridge(pose, away > 0 ? bridges[b].to(left[b], away) : bridges[b], turn, lights[b]);
        }
    }
}
