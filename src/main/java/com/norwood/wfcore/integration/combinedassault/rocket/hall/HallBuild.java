package com.norwood.wfcore.integration.combinedassault.rocket.hall;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import com.wf.combinedassault.CombinedAssault;
import com.wf.combinedassault.deck.VehicleHarness;
import com.wf.combinedassault.deck.VehicleMounts;
import com.wf.combinedassault.deck.pojo.MountPointInfo;
import com.wf.combinedassault.rail.car.Erector;
import com.wf.combinedassault.rail.car.RailCar;
import com.wf.combinedassault.rocket.RocketVehicle;
import com.wf.combinedassault.vehicle.entity.AbstractVehicle;

import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server: which part lies on which stand and how far the cranes are with joining them onto the transporter.
 * {@link HallProgram} is the motion; one step of it per powered tick.
 */
final class HallBuild {

    private static final Map<String, List<String>> PARTS = Map.of("core", List.of("soyuz_core"), "third", List.of("soyuz_third_stage"),
            "booster_ll", List.of("soyuz_booster"), "booster_lr", List.of("soyuz_booster"), "booster_ur", List.of("soyuz_booster"),
            "booster_ul", List.of("soyuz_booster"), HallProgram.TOP, List.of("soyuz_payload", "soyuz_ship"));
    private static final double SHIFT = 0.05, RISE = 0.1;
    private static final float LEVEL = 1;

    private record Part(UUID id, String vehicle) {}

    private final Map<String, Part> parts = new LinkedHashMap<>();
    private String group = "";
    private int step, tick;
    private boolean back;
    @Nullable
    private UUID car;
    private Vec3 off = Vec3.ZERO;
    private boolean changed = true;

    boolean busy() {
        return !group.isEmpty();
    }

    boolean holds(Entity part) {
        return parts.values().stream().anyMatch(p -> p.id.equals(part.getUUID()));
    }

    /** The one way a part comes onto its stand. */
    RocketVehicle put(ServerLevel level, HallFrame frame, String slot, String vehicle) {
        List<String> takes = PARTS.get(slot);
        if (takes == null || !takes.contains(vehicle)) {
            throw new IllegalArgumentException("stand " + slot + " does not take " + vehicle);
        }
        Part held = parts.get(slot);
        if (held != null && !gone(level, frame, slot, held)) {
            throw new IllegalStateException("stand " + slot + " is taken");
        }
        HallProgram.Pose pose = HallProgram.BUILD.stored(HallProgram.key(slot, vehicle));
        ResourceLocation id = CombinedAssault.modLocation(vehicle);
        Vec3 at = frame.world(pose.at());
        RocketVehicle part = slot.equals(HallProgram.TOP) ? RocketVehicle.assemble(level, id, at, frame.along().toYRot())
                : RocketVehicle.bare(level, id, at, frame.along().toYRot());
        part.empty();
        part.hold(frame.controller(), at, frame.world(pose.turn()));
        parts.put(slot, new Part(part.getUUID(), vehicle));
        changed = true;
        return part;
    }

    Component start(ServerLevel level, HallFrame frame, RocketHallMachine hall) {
        if (busy()) {
            return message("busy");
        }
        RailCar found = null;
        for (RailCar candidate : level.getEntitiesOfClass(RailCar.class, hall.bounds())) {
            if (candidate.erector() != null && fits(frame, candidate, frame.hall(candidate.position()).subtract(HallProgram.BUILD.car))) {
                found = candidate;
            }
        }
        if (found == null) {
            return message("no_car");
        }
        car = found.getUUID();
        off = frame.hall(found.position()).subtract(HallProgram.BUILD.car);
        for (String slot : HallProgram.BUILD.order) {
            if (occupant(found, slot) != null) {
                continue;
            }
            Part part = parts.get(slot);
            if (part == null || gone(level, frame, slot, part)) {
                return Component.translatable("wfcore.rocket_hall.missing." + slot);
            }
        }
        return next(found) ? message("started") : message("complete");
    }

    /** One powered tick; only while {@link #busy}. */
    void tick(ServerLevel level, HallFrame frame) {
        HallProgram program = HallProgram.BUILD;
        String slot = group.startsWith(HallProgram.TOP) ? HallProgram.TOP : group;
        RailCar transporter = level.getEntity(car) instanceof RailCar found && !found.isRemoved() ? found : null;
        if (transporter == null && !level.areEntitiesLoaded(ChunkPos.asLong(BlockPos.containing(frame.world(program.car.add(off)))))) {
            return;
        }
        boolean fits = transporter != null && fits(frame, transporter, off);
        Part part = parts.get(slot);
        RocketVehicle load = null;
        if (part != null) {
            load = level.getEntity(part.id) instanceof RocketVehicle found && !found.isRemoved() && !found.isDestroyed() ? found : null;
            if (load == null && !gone(level, frame, slot, part)) {
                return;
            }
            if ((load == null || !fits) && !back) {
                back = true;
                changed = true;
            }
        }
        if (transporter != null && !fits && transporter.erector() != null) {
            transporter.erector().jaws(0);
        }
        List<HallProgram.Step> steps = program.groups.get(group);
        if (back) {
            if (--tick < 0) {
                if (--step < 0) {
                    stop(fits ? transporter : null);
                    return;
                }
                tick = steps.get(step).ticks() - 1;
            }
        } else {
            tick++;
        }
        changed = true;
        HallProgram.Rig rig = program.at(group, step, tick);
        if (fits) {
            transporter.erector().jaws(rig.jaws());
        }
        if (load != null && !rig.load().isEmpty()) {
            load.hold(frame.controller(), frame.world(origin(rig)),
                    frame.world(program.stored(group).turn()));
        }
        if (back || tick < steps.get(step).ticks()) {
            return;
        }
        if (steps.get(step).join() != null) {
            if (load == null || !join(transporter, slot, load)) {
                back = true;
                return;
            }
            parts.remove(slot);
        }
        tick = 0;
        if (++step == steps.size()) {
            if (!fits || !next(transporter)) {
                stop(fits ? transporter : null);
            }
        }
    }

    private Vec3 origin(HallProgram.Rig rig) {
        HallProgram program = HallProgram.BUILD;
        if (!rig.aLoad().isEmpty()) {
            return rig.a().add(off.scale(rig.aCar())).add(0, -rig.aDrop() - program.bridle, program.slingGrab(group));
        }
        Vec3 nose = program.stored(group).nose();
        return HallRig.frameOrigin(rig.b().add(off.scale(rig.bCar())), rig.tilt(), nose).subtract(nose.scale(program.grab));
    }

    private boolean next(RailCar transporter) {
        for (String slot : HallProgram.BUILD.order) {
            if (occupant(transporter, slot) != null) {
                continue;
            }
            Part part = parts.get(slot);
            if (part == null) {
                break;
            }
            group = HallProgram.key(slot, part.vehicle);
            step = 0;
            tick = 0;
            back = false;
            changed = true;
            return true;
        }
        return false;
    }

    private void stop(@Nullable RailCar transporter) {
        if (transporter != null) {
            transporter.erector().jaws(0);
        }
        group = "";
        step = 0;
        tick = 0;
        back = false;
        changed = true;
    }

    /** The hall is no more: every part is an ordinary vehicle where it is. */
    void abandon(ServerLevel level) {
        for (Part part : parts.values()) {
            if (level.getEntity(part.id) instanceof RocketVehicle vehicle) {
                vehicle.free();
            }
        }
        parts.clear();
        stop(car != null && level.getEntity(car) instanceof RailCar transporter && transporter.erector() != null ? transporter : null);
    }

    private boolean gone(ServerLevel level, HallFrame frame, String slot, Part part) {
        Entity found = level.getEntity(part.id);
        if (found instanceof RocketVehicle vehicle && !vehicle.isRemoved() && !vehicle.isDestroyed()) {
            return false;
        }
        if (found == null) {
            HallProgram.Pose pose = HallProgram.BUILD.stored(HallProgram.key(slot, part.vehicle));
            Vec3 at = busy() && group.startsWith(slot) ? HallProgram.BUILD.joined(HallProgram.key(slot, part.vehicle)).at() : pose.at();
            if (!level.areEntitiesLoaded(ChunkPos.asLong(BlockPos.containing(frame.world(pose.at())))) ||
                    !level.areEntitiesLoaded(ChunkPos.asLong(BlockPos.containing(frame.world(at))))) {
                return false;
            }
        } else {
            ((RocketVehicle) found).free();
        }
        parts.remove(slot);
        changed = true;
        return true;
    }

    private static boolean fits(HallFrame frame, RailCar car, Vec3 offset) {
        Erector erector = car.erector();
        HallProgram program = HallProgram.BUILD;
        if (erector == null || !car.isRailed() || erector.angle() != 0 || erector.target() != 0
                || Math.abs(Mth.wrapDegrees(car.getYRot() - frame.along().toYRot())) > LEVEL) {
            return false;
        }
        Vec3 now = frame.hall(car.position()).subtract(program.car);
        return now.distanceToSqr(offset) < SHIFT * SHIFT && Math.abs(now.x) <= program.windowX && Math.abs(now.z) <= program.windowZ
                && Math.abs(now.y) <= RISE;
    }

    /** What already sits on the joint a slot's part goes to. */
    @Nullable
    static AbstractVehicle occupant(RailCar car, String slot) {
        AbstractVehicle core = VehicleMounts.occupantOf(car, Erector.POINT);
        if (slot.equals("core") || core == null) {
            return slot.equals("core") ? core : null;
        }
        if (slot.equals("third")) {
            return VehicleMounts.occupantOf(core, "third_stage");
        }
        if (slot.equals(HallProgram.TOP)) {
            AbstractVehicle third = VehicleMounts.occupantOf(core, "third_stage");
            return third == null ? null : VehicleMounts.occupantOf(third, "payload");
        }
        return VehicleMounts.occupantOf(core, booster(slot));
    }

    private static boolean join(@Nullable RailCar car, String slot, RocketVehicle part) {
        if (car == null) {
            return false;
        }
        AbstractVehicle core = VehicleMounts.occupantOf(car, Erector.POINT);
        AbstractVehicle carrier = switch (slot) {
            case "core" -> car;
            case HallProgram.TOP -> core == null ? null : VehicleMounts.occupantOf(core, "third_stage");
            default -> core;
        };
        if (carrier == null || occupant(car, slot) != null) {
            return false;
        }
        String point = switch (slot) {
            case "core" -> Erector.POINT;
            case "third" -> "third_stage";
            case HallProgram.TOP -> "payload";
            default -> booster(slot);
        };
        MountPointInfo joint = carrier.mountPoints.stream().filter(p -> p.id.equals(point)).findFirst().orElseThrow();
        part.free();
        if (!VehicleHarness.mount(part, carrier, joint)) {
            throw new IllegalStateException(part + " does not join " + carrier + " at " + point);
        }
        return true;
    }

    private static String booster(String slot) {
        return HallProgram.BOOSTER + switch (slot) {
            case "booster_ur" -> 3;
            case "booster_ul" -> 0;
            case "booster_ll" -> 1;
            case "booster_lr" -> 2;
            default -> throw new IllegalArgumentException(slot);
        };
    }

    private static Component message(String what) {
        return Component.translatable("wfcore.rocket_hall." + what);
    }

    /** Anything {@link #save} or {@link #view} would now say differently. */
    boolean takeChanged() {
        boolean was = changed;
        changed = false;
        return was;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        CompoundTag stands = new CompoundTag();
        parts.forEach((slot, part) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("id", part.id);
            one.putString("vehicle", part.vehicle);
            stands.put(slot, one);
        });
        tag.put("parts", stands);
        tag.putString("group", group);
        tag.putInt("step", step);
        tag.putInt("tick", tick);
        tag.putBoolean("back", back);
        if (car != null) {
            tag.putUUID("car", car);
        }
        tag.putDouble("x", off.x);
        tag.putDouble("y", off.y);
        tag.putDouble("z", off.z);
        return tag;
    }

    void load(CompoundTag tag) {
        parts.clear();
        CompoundTag stands = tag.getCompound("parts");
        for (String slot : stands.getAllKeys()) {
            CompoundTag one = stands.getCompound(slot);
            parts.put(slot, new Part(one.getUUID("id"), one.getString("vehicle")));
        }
        group = tag.getString("group");
        step = tag.getInt("step");
        tick = tag.getInt("tick");
        back = tag.getBoolean("back");
        car = tag.hasUUID("car") ? tag.getUUID("car") : null;
        off = new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"));
    }

    /** What the client draws the cranes from. */
    HallRig.View view(ServerLevel level) {
        String slot = group.startsWith(HallProgram.TOP) ? HallProgram.TOP : group;
        Part carried = busy() ? parts.get(slot) : null;
        Entity load = carried == null ? null : level.getEntity(carried.id);
        Part top = parts.get(HallProgram.TOP);
        return new HallRig.View(group, step, tick, back, off, load == null ? 0 : load.getId(),
                top != null ? top.vehicle : group.startsWith(HallProgram.TOP) ? group.substring(HallProgram.TOP.length() + 1) : "soyuz_payload");
    }

    String group() {
        return group;
    }

    int step() {
        return step;
    }

    boolean returning() {
        return back;
    }

    @Nullable
    UUID part(String slot) {
        Part part = parts.get(slot);
        return part == null ? null : part.id;
    }
}
