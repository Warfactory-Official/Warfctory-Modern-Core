package com.norwood.wfcore.client.render.assembly;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.common.machine.LightGroundVehicleFactoryMachine;
import com.norwood.wfcore.integration.combinedassault.drone.AssemblySiteMachine;
import com.norwood.wfcore.integration.combinedassault.drone.LentDrone;
import com.wf.combinedassault.render.gem.AircraftAssembly;
import com.wf.combinedassault.render.gem.VehicleAssembly.Work;
import com.wf.wflib.audio.api.AudioCategory;
import com.wf.wflib.audio.api.SoundSpec;
import com.wf.wflib.audio.api.client.Emitter;
import com.wf.wflib.drone.api.DroneEntity;
import com.wf.wflib.drone.api.DroneModels;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Aircraft built in the open by lent drones: per bridge of the plan one lifts at the hook, one works at either tool. */
final class SiteLine extends AircraftLine {

    /** Blocks, ticks: most in the air; on the way between duties; tilt's worth of acceleration; braking, <= half of it. */
    private static final double TOP = 1, CRUISE = 0.7, ACCELERATION = 0.028, LIFTING = 0.06, BRAKING = 0.013, CLOSING = 0.13;
    /** Radians, ticks. */
    private static final float TURN = 0.075F, TURNING = 0.006F, GRAVITY = 0.0245F, DRAG = 0.3F, MOST_LEAN = 0.42F;
    /** Horizontal blocks to go per block still to descend. */
    private static final double GLIDE = 0.7;
    /** A tool comes out this close to its place, blocks; ticks it takes. */
    private static final double AT_LIFT = 3, AT_WORK = 1.6;
    private static final float DEPLOY = 14;
    /** Hook below its drone; tool off the drone's hull; least height. */
    private static final float SLING = 2.2F, STANDOFF = 0.8F, LOWEST = 0.3F;
    private static final double PALLETS = 4;
    private static final double ROOM = 0.4, PUSH = 0.12, EASE_BACK = 0.94;
    /** Released drone waits this long for its entity, that near. */
    private static final int PARTING = 20;
    private static final double SAME = 2.5;
    private static final SoundSpec ROTORS = new SoundSpec(ResourceLocation.fromNamespaceAndPath("wflib", "drone.rotor_loop"), 0.85F, 1, 0, 64, 0);
    private static final MachineModel TOOL = AssemblyRig.model("site_drone_tool");
    private static final MachineModel PALLET = AssemblyRig.model("site_pallet");

    private enum Duty {
        WAIT, LIFT, WORK
    }

    private static final class Flyer {
        final ResourceLocation model;
        final float height, half, front;
        final Vector3f mount;
        Duty duty = Duty.WAIT;
        Vec3 at, before, speed = Vec3.ZERO;
        /** Where its duty wants it, last tick. */
        @Nullable Vec3 wanted;
        /** Between duties. */
        boolean underway = true;
        /** Away from other drones. */
        Vec3 push = Vec3.ZERO;
        final Vector3f lean = new Vector3f(), leanBefore = new Vector3f();
        float yaw, yawBefore, turn;
        /** Hook or tool contact, world; {@code out} 0..1 of the way there. */
        @Nullable Vec3 end, endBefore;
        float out, outBefore;
        boolean lifts;
        Vec3 normal = new Vec3(0, 1, 0);
        int light;
        /** Its entity is still, or again, in the world and drawn instead. */
        boolean embodied;
        int parting;
        @Nullable Emitter rotors;
        float spool;

        Flyer(LentDrone drone) {
            model = drone.model();
            Vec3 size = DroneModels.dimensions(model), nose = DroneModels.lens(model).subtract(DroneModels.hullCenter(model));
            height = (float) size.y;
            half = (float) size.x / 2;
            front = (float) Math.atan2(nose.x, nose.z);
            mount = DroneModels.mount(model).toVector3f();
            at = before = drone.from();
        }

        void mirror(DroneEntity drone) {
            before = new Vec3(drone.xo, drone.yo, drone.zo);
            at = drone.position();
            speed = at.subtract(before);
            wanted = null;
            float heading = drone.headingRadians(), roll = drone.getRoll(), pitch = drone.getPitch();
            yaw = yawBefore = heading + front;
            lean.set(roll * Mth.cos(heading) + pitch * Mth.sin(heading), 0, pitch * Mth.cos(heading) - roll * Mth.sin(heading));
            leanBefore.set(lean);
        }

        /** Towards {@code to}, itself moving by {@code drift}. */
        void steer(Vec3 to, Vec3 drift) {
            Vec3 off = to.subtract(at);
            double far = off.length(), pace = Math.min(CRUISE, Math.min(far * CLOSING, Math.sqrt(2 * BRAKING * far)));
            Vec3 want = limit(far < 1e-6 ? drift : drift.add(off.scale(pace / far)), TOP);
            Vec3 push = limit(want.subtract(speed), duty == Duty.LIFT ? LIFTING : ACCELERATION);
            speed = speed.add(push);
            before = at;
            at = at.add(speed);
            leanBefore.set(lean);
            Vector3f tilt = new Vector3f((float) (push.x / GRAVITY + speed.x * DRAG), 0, (float) (push.z / GRAVITY + speed.z * DRAG));
            if (tilt.length() > MOST_LEAN) {
                tilt.normalize(MOST_LEAN);
            }
            lean.lerp(tilt, 0.12F);
        }

        void face(double towards) {
            yawBefore = yaw;
            float want = 0;
            if (!Double.isNaN(towards)) {
                float off = (float) towards - yaw;
                off = (float) Math.atan2(Math.sin(off), Math.cos(off));
                want = Math.copySign(Math.min(TURN, Math.min(Math.abs(off) * 0.1F, Mth.sqrt(TURNING * Math.abs(off)))), off);
            }
            turn += Mth.clamp(want - turn, -TURNING, TURNING);
            yaw += turn;
        }

        void tool(@Nullable Vec3 end, boolean lifts, boolean there) {
            outBefore = out;
            endBefore = this.end;
            boolean same = end != null && (out == 0 || lifts == this.lifts);
            if (same) {
                this.end = end;
                this.lifts = lifts;
                if (endBefore == null || outBefore == 0) {
                    endBefore = end;
                }
            }
            out = Mth.clamp(out + (same && there ? 1 : -1) / DEPLOY, 0, 1);
        }

        void hear() {
            spool = Mth.lerp(0.12F, spool, parting > 0 ? 0 : 1);
            if (rotors == null || rotors.isStopped()) {
                rotors = WorkshopSounds.near(ROTORS, at) ? WorkshopSounds.play(Emitter.tracking(ROTORS, AudioCategory.VEHICLES, () -> at, true)) : null;
            }
            if (rotors != null) {
                rotors.setLevel(spool);
                rotors.setPitchScale((float) Mth.clamp(1 + 0.35 * speed.y + 0.15 * speed.horizontalDistance(), 0.8, 1.4));
            }
        }

        void silence() {
            if (rotors != null) {
                rotors.fadeOut(6);
                rotors = null;
            }
        }

        private static Vec3 limit(Vec3 v, double most) {
            double length = v.length();
            return length > most ? v.scale(most / length) : v;
        }
    }

    private final @Nullable ResourceLocation wanted;
    private final AssemblySiteMachine site;
    private final Map<UUID, Flyer> flyers = new HashMap<>();
    private final List<Flyer> parting = new ArrayList<>();
    private AircraftAssembly.Bridge @Nullable [] bridges;
    private int time;

    SiteLine(AssemblySiteMachine site) {
        this(site, Vec3.atBottomCenterOf(site.getSpawnPos(site.wanted())));
    }

    private SiteLine(AssemblySiteMachine site, Vec3 middle) {
        super(AABB.ofSize(middle, 4, 8, 4), middle, site.getSpawnYaw(), site.getClearanceBox().inflate(8));
        this.site = site;
        wanted = site.wanted();
    }

    /** Class load declares the models. */
    static void init() {}

    @Override
    boolean fits(LightGroundVehicleFactoryMachine machine) {
        return machine == site && site.wanted() != null && site.wanted().equals(wanted) && yaw == site.getSpawnYaw();
    }

    @Override
    @Nullable AircraftAssembly open(ResourceLocation vehicle, ClientLevel level) {
        return AircraftAssembly.flown(vehicle, level, origin, yaw, duration, Math.max(1, site.crews()));
    }

    @Override
    boolean resumes() {
        return true;
    }

    @Override
    void work(ClientLevel level, boolean running) {
        bridges = build.bridges(shown / duration);
        for (int b = 0; running && b < bridges.length; b++) {
            for (int side = 0; side < 2; side++) {
                AircraftAssembly.Arm arm = bridges[b].arms()[side];
                hear(b * 3 + side, arm);
                if (arm.work() == Work.WELD) {
                    weld(level, arm);
                }
            }
            hear(b * 3 + 2, bridges[b]);
        }
    }

    @Override
    void release() {
        super.release();
        if (site.isRemoved()) {
            flyers.values().forEach(Flyer::silence);
            parting.forEach(Flyer::silence);
        }
    }

    @Override
    void tick(ClientLevel level, LightGroundVehicleFactoryMachine machine) {
        bridges = null;
        super.tick(level, machine);
        time++;
        if (handover > 0 || !ready()) {
            bridges = null;
        }
        List<LentDrone> all = site.drones();
        List<LentDrone> byWidth = new ArrayList<>(all);
        byWidth.sort(Comparator.comparingDouble(LentDrone::width).reversed());
        List<DroneEntity> entities = all.isEmpty() && flyers.isEmpty() && parting.isEmpty() ? List.of() :
                level.getEntitiesOfClass(DroneEntity.class, bounds.inflate(8));
        flyers.entrySet().removeIf(entry -> {
            boolean gone = all.stream().noneMatch(drone -> drone.id().equals(entry.getKey()));
            if (gone) {
                parting.add(entry.getValue());
            }
            return gone;
        });
        parting.removeIf(flyer -> {
            boolean gone = ++flyer.parting > PARTING || entities.stream().anyMatch(drone -> drone.position().closerThan(flyer.at, SAME));
            if (gone) {
                flyer.silence();
            } else {
                flyer.steer(flyer.wanted == null ? flyer.at : flyer.wanted, Vec3.ZERO);
                flyer.face(Double.NaN);
                flyer.tool(null, false, false);
                flyer.hear();
            }
            return gone;
        });
        separate();
        for (int k = 0; k < byWidth.size(); k++) {
            LentDrone drone = byWidth.get(k);
            Vec3 gate = site.gate(all.indexOf(drone));
            Flyer flyer = flyers.computeIfAbsent(drone.id(), id -> new Flyer(drone));
            DroneEntity entity = entities.stream().filter(e -> e.getUUID().equals(drone.id())).findFirst().orElse(null);
            flyer.embodied = entity != null;
            if (entity != null) {
                flyer.mirror(entity);
            } else {
                fly(flyer, k, gate, AssemblySiteMachine.homeward(gate, drone.home()));
            }
            flyer.hear();
            flyer.light = LevelRenderer.getLightColor(level, BlockPos.containing(flyer.at));
        }
    }

    /** Rotors meet beside a part both work on. */
    private void separate() {
        for (Flyer a : flyers.values()) {
            Vec3 away = Vec3.ZERO;
            for (Flyer b : flyers.values()) {
                Vec3 d = a.at.subtract(b.at);
                double flat = d.horizontalDistance(), need = a.half + b.half + ROOM;
                if (a != b && flat < need && Math.abs(d.y) < a.height + ROOM) {
                    Vec3 way = flat > 0.05 ? new Vec3(d.x / flat, 0, d.z / flat) : new Vec3(System.identityHashCode(a) < System.identityHashCode(b) ? 1 : -1, 0, 0);
                    away = away.add(way.scale((need - flat) * PUSH));
                }
            }
            a.push = a.push.scale(EASE_BACK).add(away);
        }
    }

    private void fly(Flyer flyer, int rank, Vec3 gate, double homeward) {
        int crews = bridges == null ? 0 : bridges.length, worker = rank - crews;
        Duty duty = rank < crews ? Duty.LIFT : worker < 2 * crews ? Duty.WORK : Duty.WAIT;
        if (duty != flyer.duty) {
            flyer.duty = duty;
            flyer.underway = true;
            flyer.wanted = null;
        }
        Vec3 to, end = null;
        double face = Double.NaN;
        switch (duty) {
            case LIFT -> {
                end = world(bridges[rank].hook());
                to = end.add(0, SLING - flyer.mount.y, 0);
            }
            case WORK -> {
                AircraftAssembly.Arm arm = bridges[worker / 2].arms()[worker % 2];
                end = world(arm.at());
                flyer.normal = new Vec3(along.transformDirection(new Vector3f(arm.normal())));
                double flat = flyer.normal.horizontalDistance();
                to = end.add(flyer.normal.scale(STANDOFF + flyer.half * flat)).subtract(0, flyer.height / 2 * flat, 0);
                to = new Vec3(to.x, Math.max(middle.y + LOWEST, to.y), to.z);
                if (flat > 0.5) {
                    face = Math.atan2(-flyer.normal.x, -flyer.normal.z);
                }
            }
            default -> {
                to = site.leaving() ? gate : gate.add(0, 0.15 * Mth.sin((time + rank * 31) * 0.07F), 0);
                face = homeward + flyer.front;
            }
        }
        to = to.add(flyer.push);
        Vec3 drift = flyer.wanted == null ? Vec3.ZERO : to.subtract(flyer.wanted), off = to.subtract(flyer.at);
        flyer.wanted = to;
        double reach = duty == Duty.LIFT ? AT_LIFT : AT_WORK, flat = off.horizontalDistance();
        flyer.underway &= off.length() > reach / 2;
        if (flyer.underway) {
            // Over the aircraft, not through it: up before across, across before down.
            double rise = Math.clamp(1 - (off.y - 2) / 6, 0, 1);
            to = new Vec3(flyer.at.x + off.x * rise, off.y < 0 ? Math.min(flyer.at.y, to.y + flat * GLIDE) : to.y, flyer.at.z + off.z * rise);
            if (flat > 6) {
                face = Math.atan2(off.x, off.z) + flyer.front;
            }
        }
        flyer.steer(to, drift);
        flyer.face(face);
        flyer.tool(end, duty == Duty.LIFT, !flyer.underway && off.length() < reach);
    }

    @Override
    void draw(Matrix4f view, Vec3 camera, float partial) {
        if (ready()) {
            Matrix4f pose = at(view, camera, middle).mul(along);
            drawBuild(view, camera, pose, Mth.lerp(partial, shownBefore, shown) / duration);
            if (handover == 0) {
                Vector3f[] yard = build.yard();
                int count = Math.max(1, (int) ((yard[1].z - yard[0].z) / PALLETS));
                for (int k = 0; k <= count; k++) {
                    float z = Mth.lerp((float) k / count, yard[0].z, yard[1].z);
                    for (int side = -1; side < 2; side += 2) {
                        float x = side * yard[0].x;
                        AssemblyRig.draw(PALLET, pose, light, (name, m) -> m.translation(x, 0, z));
                    }
                }
            }
        }
        for (Flyer flyer : flyers.values()) {
            if (!flyer.embodied) {
                draw(flyer, view, camera, partial);
            }
        }
        for (Flyer flyer : parting) {
            draw(flyer, view, camera, partial);
        }
    }

    private void draw(Flyer flyer, Matrix4f view, Vec3 camera, float partial) {
        Vec3 at = flyer.before.lerp(flyer.at, partial);
        Vector3f lean = new Vector3f(flyer.leanBefore).lerp(flyer.lean, partial);
        Matrix4f pose = new Matrix4f().rotate(new Quaternionf().rotationAxis(lean.length(), new Vector3f(lean.z, 0, -lean.x).normalize(new Vector3f())))
                .rotateY(flyer.yawBefore + (flyer.yaw - flyer.yawBefore) * partial - flyer.front);
        if (lean.lengthSquared() < 1e-8F) {
            pose.rotationY(flyer.yawBefore + (flyer.yaw - flyer.yawBefore) * partial - flyer.front);
        }
        Matrix4f place = at(view, camera, at);
        SiteDrone.draw(flyer.model, new Matrix4f(place).mul(pose), time + partial, flyer.light);
        float out = Mth.lerp(partial, flyer.outBefore, flyer.out);
        if (flyer.end == null || out <= 0) {
            return;
        }
        Vec3 end = flyer.endBefore == null ? flyer.end : flyer.endBefore.lerp(flyer.end, partial);
        Vector3f from = pose.transformPosition(new Vector3f(flyer.mount)), to = end.subtract(at).toVector3f();
        to = new Vector3f(from).lerp(to, 0.15F + 0.85F * out * out * (3 - 2 * out));
        float size = Math.min(1, out * 3);
        boolean lifts = flyer.lifts;
        Vector3f up = lifts ? new Vector3f(0, 1, 0) : flyer.normal.toVector3f();
        Vector3f tip = new Vector3f(to).fma((lifts ? 0.4F : 0.3F) * size, up), way = new Vector3f(from).sub(tip);
        Matrix4f rod = new Matrix4f().translation(tip).rotate(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), way)).scale(size, way.length(), size);
        Matrix4f head = new Matrix4f().translation(to).rotate(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), up)).scale(size);
        AssemblyRig.draw(TOOL, place, flyer.light, (name, m) -> {
            if (name.equals(lifts ? "cable" : "lance")) {
                m.set(rod);
            } else if (name.equals(lifts ? "hook" : "nozzle")) {
                m.set(head);
            } else {
                m.scaling(0);
            }
        });
    }
}
