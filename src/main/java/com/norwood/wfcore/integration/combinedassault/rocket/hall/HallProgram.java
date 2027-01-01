package com.norwood.wfcore.integration.combinedassault.rocket.hall;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The hall's build motion, {@code /wfcore_layouts/rocket_hall_build.json}: keyframes per group, cleared against the
 * hall, its fittings, the transporter and the rocket for a car within {@link #windowX} / {@link #windowZ} of
 * {@link #car}. Hall coordinates: column, row, slice of {@link RocketHall#slices}.
 */
final class HallProgram {

    static final String BOOSTER = "booster_", TOP = "top";

    /** Both crane hooks, sling and frame state at one instant. */
    record Rig(Vec3 a, float aCar, float aOpen, float aDrop, float aRadius0, float aRadius1, Vec3 b, float bCar, float tilt, float jaws,
               String frame, String aLoad, String bLoad) {

        Rig blend(Rig to, float w) {
            return new Rig(a.lerp(to.a, w), Mth.lerp(w, aCar, to.aCar), Mth.lerp(w, aOpen, to.aOpen), Mth.lerp(w, aDrop, to.aDrop),
                    Mth.lerp(w, aRadius0, to.aRadius0), Mth.lerp(w, aRadius1, to.aRadius1), b.lerp(to.b, w), Mth.lerp(w, bCar, to.bCar),
                    Mth.lerp(w, tilt, to.tilt), Mth.lerp(w, jaws, to.jaws), to.frame, to.aLoad, to.bLoad);
        }

        /** Slot carried, "" = neither crane has one. */
        String load() {
            return aLoad.isEmpty() ? bLoad : aLoad;
        }
    }

    /** @param join slot that is joined on when this step ends */
    record Step(Rig rig, int ticks, @Nullable String join) {}

    record Pose(Vec3 at, Quaternionf turn) {

        Vec3 nose() {
            Vector3f up = turn.transform(new Vector3f(0, 1, 0));
            return new Vec3(up.x, up.y, up.z);
        }
    }

    record Stand(String kind, float x, float z, float pads, float saddle) {}

    static final HallProgram BUILD = read();

    final Vec3 car;
    final double windowX, windowZ;
    final double eye, eyeHook, grab, bridle;
    final Rig idle;
    /** Slots in the order they are joined. */
    final List<String> order = new ArrayList<>();
    /** By group: a slot, or {@code top_<part>}. */
    final Map<String, List<Step>> groups = new LinkedHashMap<>();
    private final Map<String, Pose> stored = new LinkedHashMap<>(), joined = new LinkedHashMap<>();
    /** Stored pose key -> stands under it. */
    final Map<String, List<Stand>> stands = new LinkedHashMap<>();
    private final Map<String, Vec3> parks = new LinkedHashMap<>();
    private final JsonObject slingGrab;

    private HallProgram(JsonObject json) {
        car = vec(json.getAsJsonArray("car"));
        windowX = json.getAsJsonObject("window").get("x").getAsDouble();
        windowZ = json.getAsJsonObject("window").get("z").getAsDouble();
        eye = json.get("eye").getAsDouble();
        eyeHook = json.get("eye_hook").getAsDouble();
        grab = json.get("grab").getAsDouble();
        bridle = json.get("bridle").getAsDouble();
        slingGrab = json.getAsJsonObject("sling_grab");
        idle = rig(json.getAsJsonObject("idle"));
        json.getAsJsonArray("order").forEach(s -> order.add(s.getAsString()));
        json.getAsJsonObject("park").entrySet().forEach(e -> parks.put(e.getKey(), vec(e.getValue().getAsJsonArray())));
        for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("slots").entrySet()) {
            stored.put(e.getKey(), pose(e.getValue().getAsJsonObject().getAsJsonObject("stored")));
            joined.put(e.getKey(), pose(e.getValue().getAsJsonObject().getAsJsonObject("final")));
        }
        for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("stands").entrySet()) {
            List<Stand> out = new ArrayList<>();
            e.getValue().getAsJsonArray().forEach(s -> {
                JsonObject o = s.getAsJsonObject();
                out.add(new Stand(o.get("kind").getAsString(), o.get("x").getAsFloat(), o.get("z").getAsFloat(), o.get("pads").getAsFloat(),
                        o.get("saddle").getAsFloat()));
            });
            stands.put(e.getKey(), out);
        }
        for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("groups").entrySet()) {
            List<Step> steps = new ArrayList<>();
            e.getValue().getAsJsonArray().forEach(s -> {
                JsonObject o = s.getAsJsonObject();
                steps.add(new Step(rig(o), o.get("t").getAsInt(), o.has("join") ? o.get("join").getAsString() : null));
            });
            groups.put(e.getKey(), steps);
        }
    }

    /** Key of {@link #stored}, {@link #joined}, {@link #stands} and {@link #groups}; {@code part} = the top's vehicle. */
    static String key(String slot, String part) {
        return slot.equals(TOP) ? TOP + "_" + part : slot;
    }

    Pose stored(String key) {
        return Objects.requireNonNull(stored.get(key), key);
    }

    Pose joined(String key) {
        return Objects.requireNonNull(joined.get(key), key);
    }

    Vec3 park(String frame) {
        return Objects.requireNonNull(parks.get(frame), frame);
    }

    /** Distance from a slung part's origin to its grab point, along the slice axis; {@code key} a sling crane's group. */
    double slingGrab(String key) {
        return slingGrab.get(key.startsWith(TOP) ? key.substring(TOP.length() + 1) : key).getAsDouble();
    }

    /** State {@code tick} ticks into step {@code step} of {@code group}. */
    Rig at(String group, int step, float tick) {
        List<Step> steps = groups.get(group);
        Rig from = step == 0 ? idle : steps.get(step - 1).rig;
        Step to = steps.get(step);
        float t = Mth.clamp(tick / to.ticks, 0, 1);
        return from.blend(to.rig, t * t * (3 - 2 * t));
    }

    private static Rig rig(JsonObject o) {
        JsonArray radius = o.getAsJsonArray("aR");
        return new Rig(vec(o.getAsJsonArray("a")), o.get("ac").getAsFloat(), o.get("ao").getAsFloat(), o.get("aD").getAsFloat(),
                radius.get(0).getAsFloat(), radius.get(1).getAsFloat(), vec(o.getAsJsonArray("b")), o.get("bc").getAsFloat(),
                o.get("tilt").getAsFloat(), o.get("jaws").getAsFloat(), o.get("hold").getAsString(), o.get("al").getAsString(),
                o.get("bl").getAsString());
    }

    private static Pose pose(JsonObject o) {
        JsonArray rows = o.getAsJsonArray("turn");
        Matrix3f m = new Matrix3f();
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                m.set(column, row, rows.get(row).getAsJsonArray().get(column).getAsFloat());
            }
        }
        return new Pose(vec(o.getAsJsonArray("pos")), m.getNormalizedRotation(new Quaternionf()));
    }

    private static Vec3 vec(JsonArray xyz) {
        return new Vec3(xyz.get(0).getAsDouble(), xyz.get(1).getAsDouble(), xyz.get(2).getAsDouble());
    }

    private static HallProgram read() {
        String path = "/wfcore_layouts/rocket_hall_build.json";
        try (Reader in = new InputStreamReader(Objects.requireNonNull(HallProgram.class.getResourceAsStream(path), path), StandardCharsets.UTF_8)) {
            return new HallProgram(JsonParser.parseReader(in).getAsJsonObject());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
