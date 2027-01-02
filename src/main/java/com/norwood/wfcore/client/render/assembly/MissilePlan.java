package com.norwood.wfcore.client.render.assembly;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

import com.norwood.wfcore.common.machine.MissileBuildingStructure;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Order a lying missile goes together in, and the crane's two arms doing it: rings from tail to nose, each in four
 * panels, the lower two first, then what is hinged on the body. A pure function of progress 0..1. Hall coordinates:
 * column, row, slice of {@link MissileBuildingStructure#SLICES}.
 */
final class MissilePlan {

    /** Least length of a ring, blocks: a plate of the cutter. */
    static final float RING = 0.9F;
    /** Least ticks for one panel an arm. */
    private static final float ROUND = 48;
    /** Share of the build in which the body is whole, and all of it; then the crane goes home. */
    static final float BODY = 0.78F, WHOLE = 0.94F;
    /** Share in which the crane comes. */
    private static final float LEAD = 0.03F;

    /** Column missiles lie along, height of the rails, the crane's place between two builds. */
    static final float MID = MissileBuildingStructure.WIDTH - 4.5F, RAILS = 7, PARK = 3;
    /** Of the arms, 1 = as in {@link AssemblyRig}. */
    static final float SIZE = 0.55F;
    static final float UPPER = AssemblyRig.UPPER * SIZE, FORE = AssemblyRig.FORE * SIZE, TOOL = AssemblyRig.TOOL * SIZE;
    static final float REACH = AssemblyRig.REACH * SIZE;
    /** Shoulder below the rails at its highest, and at its lowest. */
    private static final float HANG = 0.62F + AssemblyRig.SHOULDER * SIZE, LOW = 3.7F;
    /** Shoulder from {@link #MID}: clear of the hoist, clear of the runway beams. */
    private static final float INNER = 1.05F, OUTER = 2.2F;

    /** The bridge from the ring it works on, towards the nose: elbows bend along the hall, where there is room. */
    static final float AHEAD = 1.2F;
    /** Places a shoulder is looked for at, across and down; how finely its way is planned. */
    private static final int ACROSS = 10, DOWN = 16, STEPS = 8;
    /** Blocks between the middle of an arm and a wall, and the missile. */
    private static final float THICK = 0.2F, NEAR = 0.1F;

    /** Parts carts: one on the walkway, one on the floor. */
    static final float CART = 0.6F;
    static final float[] CART_X = {MID + 3, MID - 3}, CART_FLOOR = {3, 1};
    private static final float CART_TOP = 1.3F * CART;
    /** Where loads are taken, on the carts' inner halves: a runway beam is above the one at the wall. */
    private static final float[] TAKEN = {MID + 2.75F, MID - 2.75F};
    /** Half the width of a load on a cart at most, and its height. */
    private static final float LOAD = 0.43F, DEEP = 0.45F;

    /** Shares of a round: load shown, reached, gripped, over its place, in it, let go. */
    private static final float SHOWN = 0.1F, FETCH = 0.34F, GRIP = 0.38F, OVER = 0.74F, SEATED = 0.85F, LOOSE = 0.9F;
    /** A load goes on straight from this far. */
    private static final float OFF = 0.6F;
    /** Share of a round by which a load is between the posts. */
    private static final float BESIDE = 0.79F;
    /** Tools go past wings at this height; share of a round by which a load is up there. */
    private static final float ROUND_WING = 4, RAISED = 0.54F;
    /** Half an airframe's width from which on it is worked on from above only, in halves instead of quarters. */
    private static final float WIDE = 1.6F;

    /** {@code at}: tool contact; {@code angle} of the normal from the work to the tool, about the hall's length, 0 = towards the wall. */
    record Tool(Vector3f shoulder, Vector3f at, float angle) {

        Vector3f normal() {
            return new Vector3f(Mth.cos(angle), Mth.sin(angle), 0);
        }

        Vector3f wrist() {
            return normal().mul(TOOL).add(at);
        }
    }

    /** @param arms wall side, open side */
    record Crane(float z, Tool[] arms) {}

    /** {@code at}, {@code shoulder}: z from the bridge. */
    private record Key(float time, Vector3f at, float angle, @Nullable Vector3f shoulder) {

        private Key until(float later) {
            return new Key(later, at, angle, shoulder);
        }
    }

    private static final class Load {

        final List<Integer> parts = new ArrayList<>();
        int side;
        float angle;
        /** Where it is held, in its place. */
        Vector3f grip;
        /** Size on the cart; below the grip, across the arm. */
        float small, depth, half;
        float from, span;
        /** Of one that comes from the side or below; else null. */
        Vector3f @Nullable [] skin;

        /** How much of it and of the arm's tool goes through the stands from {@link #OFF} on. */
        int fouls(List<MissileStand> stands, Way way) {
            int fouls = 0;
            float x = Mth.cos(angle), y = Mth.sin(angle), past = way.past;
            Vector3f from = way.from(this);
            for (MissileStand stand : stands) {
                for (int i = 0; i <= 15; i++) {
                    // In, and straight out again.
                    float off = i > 10 ? OFF * (i - 10) / 5 : in(i, past), z = i > 10 ? 0 : along(i, past);
                    float dx = off * (i > 10 ? x : from.x), dy = off * (i > 10 ? y : from.y);
                    for (float arm = 0.15F; arm < TOOL + 0.5F; arm += 0.1F) {
                        fouls += stand.solid(grip.x + dx + arm * x, grip.y + dy + arm * y, grip.z + z, arm < TOOL ? NEAR : THICK) ? 5 : 0;
                    }
                }
                for (Vector3f p : skin) {
                    if (p.z + past < stand.z() - 0.6F || p.z > stand.z() + 0.6F) {
                        continue;
                    }
                    for (int i = 0; i < 10; i++) {
                        float off = in(i, past);
                        fouls += stand.solid(p.x + off * from.x, p.y + off * from.y, p.z + along(i, past), -0.03F) ? 1 : 0;
                    }
                }
            }
            return fouls;
        }

        private static float in(int step, float past) {
            return past == 0 ? OFF * (10 - step) / 10F : Math.max(0, OFF * (5 - step) / 5F);
        }

        private static float along(int step, float past) {
            return step < 5 ? past : past * (10 - step) / 5F;
        }
    }

    /**
     * Into its place from the last {@link #OFF}.
     *
     * @param past how far up the hall a load is when it goes between a stand's posts, 0 = straight in
     * @param over the posts and down a pad's slope, instead of as the tool points
     */
    private record Way(float past, boolean over) {

        private static final List<Way> ALL = List.of(new Way(0, false), new Way(0, true), new Way(0.3F, false), new Way(0.5F, false),
                new Way(0.7F, false), new Way(0.9F, false), new Way(1.2F, false), new Way(1.5F, false), new Way(0.3F, true), new Way(0.6F, true));

        /** Where from, one block long. */
        private Vector3f from(Load load) {
            float angle = over ? mirrored(load.side, MissileStand.LEAN) : load.angle;
            return new Vector3f(Mth.cos(angle), Mth.sin(angle), 0);
        }
    }

    final int rings;
    List<MissileStand> stands = List.of();
    private final Load[] of;
    private final boolean wide;
    private final List<List<Key>> arms = List.of(new ArrayList<>(), new ArrayList<>());
    private final List<float[]> bridge = new ArrayList<>();

    /**
     * @param skin   per part
     * @param fitted per part: hinged on the body
     * @param axis   through the missile, x and y
     * @param ticks  the build takes
     */
    MissilePlan(Vector3f[][] skin, boolean[] fitted, Vector3f axis, float halfWidth, float ticks) {
        wide = halfWidth > WIDE;
        of = new Load[skin.length];
        Vector3f[] centres = Arrays.stream(skin).map(MissilePlan::middle).toArray(Vector3f[]::new);
        float tail = Float.MAX_VALUE, nose = -Float.MAX_VALUE;
        for (int i = 0; i < skin.length; i++) {
            if (!fitted[i]) {
                tail = Math.min(tail, centres[i].z);
                nose = Math.max(nose, centres[i].z);
            }
        }
        float ring = Math.max(RING, (nose - tail) / Math.max(1, Mth.floor((BODY - LEAD) * ticks / (2 * ROUND)) - 1));
        TreeMap<Integer, Load> panels = new TreeMap<>();
        List<Load> hinged = new ArrayList<>();
        for (int i = 0; i < skin.length; i++) {
            float x = centres[i].x - axis.x, y = centres[i].y - axis.y;
            Load load;
            if (fitted[i]) {
                load = new Load();
                hinged.add(load);
                load.side = x >= 0 ? 0 : 1;
                float up = (float) Math.atan2(y, Math.abs(x));
                load.angle = mirrored(load.side, Math.max(up, -Mth.HALF_PI / 2));
            } else {
                // ring, lower / upper, side
                int side = x >= 0 ? 0 : 1, upper = wide || y >= 0 ? 1 : 0;
                load = panels.computeIfAbsent(4 * Mth.floor((centres[i].z - tail) / ring) + 2 * upper + side, k -> new Load());
                load.side = side;
                load.angle = mirrored(side, (upper == 1 ? 1 : -1) * Mth.HALF_PI / 2);
            }
            load.parts.add(i);
            of[i] = load;
        }

        List<Load[]> body = new ArrayList<>(), last = new ArrayList<>();
        int before = -1, count = 0;
        for (var entry : panels.entrySet()) {
            int round = entry.getKey() / 2;
            if (round != before) {
                body.add(new Load[2]);
                count += round / 2 != before / 2 || before < 0 ? 1 : 0;
                before = round;
            }
            body.getLast()[entry.getValue().side] = entry.getValue();
        }
        rings = count;
        for (Load load : hinged) {
            if (last.isEmpty() || last.getLast()[load.side] != null) {
                last.add(new Load[2]);
            }
            last.getLast()[load.side] = load;
        }

        List<Vector3f> bare = new ArrayList<>();
        for (int i = 0; i < skin.length; i++) {
            if (!fitted[i]) {
                bare.addAll(Arrays.asList(skin[i]));
            }
        }
        List<Load> low = Arrays.stream(of).distinct().filter(load -> !wide && Mth.sin(load.angle) < 0.5F).toList();
        for (Load load : low) {
            load.skin = load.parts.stream().flatMap(i -> Arrays.stream(skin[i])).toArray(Vector3f[]::new);
        }
        Map<Long, List<Load>> built = built(skin);
        for (Load load : low) {
            hold(load, skin, built);
        }
        stands = MissileStand.under(bare, axis, wide, stand -> {
            double trouble = 0;
            for (Load load : low) {
                int least = Integer.MAX_VALUE;
                for (Way way : Way.ALL) {
                    least = Math.min(least, load.fouls(List.of(stand), way));
                }
                trouble += 0.3 * least;
            }
            return trouble;
        });

        Key[] rest = {rest(0), rest(1)};
        for (int side = 0; side < 2; side++) {
            arms.get(side).add(rest[side]);
        }
        bridge.add(new float[]{0, PARK});
        float whole = last.isEmpty() ? WHOLE : BODY;
        rounds(body, LEAD, whole, skin, rest, built);
        rounds(last, whole, WHOLE, skin, rest, built);
        for (int side = 0; side < 2; side++) {
            arms.get(side).add(rest[side].until(WHOLE + (1 - WHOLE) / 3));
            arms.get(side).add(rest[side].until(1));
        }
        bridge.add(new float[]{WHOLE + (1 - WHOLE) / 6, bridge.getLast()[1]});
        bridge.add(new float[]{1, PARK});
        for (int side = 0; side < 2; side++) {
            hang(side, built);
        }
    }

    private static float mirrored(int side, float angle) {
        return side == 0 ? angle : Mth.PI - angle;
    }

    private static Vector3f middle(Vector3f[] points) {
        Vector3f lo = new Vector3f(Float.MAX_VALUE), hi = new Vector3f(-Float.MAX_VALUE);
        for (Vector3f p : points) {
            lo.min(p);
            hi.max(p);
        }
        return lo.add(hi).div(2);
    }

    private static Key rest(int side) {
        float x = MID + (side == 0 ? 1.3F : -1.3F);
        return new Key(0, new Vector3f(x, 4.5F, -AHEAD), Mth.HALF_PI, new Vector3f(x, RAILS - HANG, 0));
    }

    /** Arm of a crane with nothing to do, at {@link #PARK}. */
    static Tool resting(int side) {
        Key rest = rest(side);
        return new Tool(rest.shoulder.add(0, 0, PARK), rest.at.add(0, 0, PARK), rest.angle);
    }

    private void rounds(List<Load[]> rounds, float from, float to, Vector3f[][] skin, Key[] rest, Map<Long, List<Load>> built) {
        float span = (to - from) / Math.max(1, rounds.size());
        for (Load[] round : rounds) {
            float z = 0;
            int n = 0;
            for (Load load : round) {
                if (load != null) {
                    hold(load, skin, built);
                    z += load.grip.z;
                    n++;
                }
            }
            z = z / n + AHEAD;
            if (from > LEAD) {
                bridge.add(new float[]{from, bridge.getLast()[1]});
            }
            Way way = way(round);
            float past = way.past;
            bridge.add(new float[]{from + FETCH * span, z + past});
            if (past > 0) {
                bridge.add(new float[]{from + BESIDE * span, z + past});
                bridge.add(new float[]{from + SEATED * span, z});
            }
            for (int side = 0; side < 2; side++) {
                List<Key> keys = arms.get(side);
                Load load = round[side];
                if (load == null) {
                    keys.add(rest[side].until(from + FETCH * span));
                    keys.add(rest[side].until(from + span));
                    continue;
                }
                load.from = from;
                load.span = span;
                Vector3f cart = new Vector3f(TAKEN[side], CART_FLOOR[side] + CART_TOP + 0.02F + load.depth * load.small, -AHEAD);
                Vector3f seat = new Vector3f(load.grip).sub(0, 0, z);
                Vector3f over = new Vector3f(Mth.cos(load.angle), Mth.sin(load.angle), 0).mul(OFF).add(seat);
                Key fetch = new Key(from + FETCH * span, cart, Mth.HALF_PI, null);
                Key above = new Key(from + OVER * span, load.skin == null ? over : way.from(load).mul(OFF).add(seat), load.angle, null);
                Key away = new Key(from + span, over, load.angle, null);
                Key put = new Key(from + SEATED * span, seat, load.angle, null);
                // Round a wing, not through it.
                Key out = new Key(0, new Vector3f(cart.x, Math.max(cart.y, ROUND_WING), cart.z), Mth.HALF_PI, null);
                if (wide) {
                    keys.add(out.until(from + 0.55F * FETCH * span));
                }
                keys.addAll(List.of(fetch, fetch.until(from + GRIP * span)));
                if (wide) {
                    keys.add(out.until(from + RAISED * span));
                }
                if (way.over) {
                    // Down to the posts, not up past them.
                    Vector3f high = new Vector3f(above.at).lerp(cart, 0.3F);
                    high.y = Math.max(high.y, above.at.y + 0.2F);
                    keys.add(new Key(from + Mth.lerp(0.7F, GRIP, OVER) * span, high, Mth.lerp(0.7F, Mth.HALF_PI, load.angle), null));
                }
                if (past > 0) {
                    keys.add(above);
                    keys.addAll(List.of(put.until(from + BESIDE * span), put, put.until(from + LOOSE * span), away));
                    continue;
                }
                keys.addAll(List.of(above, put, put.until(from + LOOSE * span), away));
            }
            from += span;
        }
    }

    /** The way on which both loads of a round get past the stands. */
    private Way way(Load[] round) {
        int least = Integer.MAX_VALUE;
        Way best = null;
        for (Way way : Way.ALL) {
            int fouls = 0;
            for (Load load : round) {
                fouls += load == null || load.skin == null ? 0 : load.fouls(stands, way);
            }
            if (fouls < least) {
                least = fouls;
                best = way;
            }
        }
        return best;
    }

    private void hold(Load load, Vector3f[][] skin, Map<Long, List<Load>> built) {
        if (wide) {
            load.angle = Mth.HALF_PI;
        }
        Vector3f normal = new Vector3f(Mth.cos(load.angle), Mth.sin(load.angle), 0);
        Vector3f middle = middle(load.parts.stream().flatMap(i -> Arrays.stream(skin[i])).toArray(Vector3f[]::new));
        float best = Float.MAX_VALUE;
        for (int part : load.parts) {
            for (Vector3f p : skin[part]) {
                Vector3f off = new Vector3f(p).sub(middle);
                float out = off.dot(normal), cost = off.fma(-out, normal).length() - (wide ? 2 : 0.3F) * out;
                if (cost < best && !free(load, p, normal, built)) {
                    cost += 10;
                }
                if (cost < best) {
                    best = cost;
                    load.grip = p;
                }
            }
        }
        load.depth = load.half = 0;
        for (int part : load.parts) {
            for (Vector3f p : skin[part]) {
                Vector3f off = new Vector3f(p).sub(load.grip);
                load.depth = Math.max(load.depth, -off.dot(normal));
                load.half = Math.max(load.half, Math.abs(off.x * normal.y - off.y * normal.x));
            }
        }
        load.small = Math.min(1, Math.min(LOAD / load.half, DEEP / load.depth));
    }

    /** Nothing but the load itself where the tool comes from. */
    private boolean free(Load load, Vector3f grip, Vector3f normal, Map<Long, List<Load>> built) {
        for (float off = 0.15F; off < TOOL + OFF; off += 0.1F) {
            if (stand(grip.x + off * normal.x, grip.y + off * normal.y, grip.z, THICK)) {
                return false;
            }
            if (off > TOOL + 0.2F) {
                continue;
            }
            for (Load other : built.getOrDefault(voxel(grip.x + off * normal.x, grip.y + off * normal.y, grip.z), List.of())) {
                if (other != load) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean stand(float x, float y, float z, float room) {
        for (MissileStand stand : stands) {
            if (stand.solid(x, y, z, room)) {
                return true;
            }
        }
        return false;
    }

    private static long voxel(float x, float y, float z) {
        return BlockPos.asLong(Mth.floor(x * 8), Mth.floor(y * 8), Mth.floor(z * 8));
    }

    /** What is in an eighth of a block, and {@link #NEAR} around it. */
    private Map<Long, List<Load>> built(Vector3f[][] skin) {
        Map<Long, List<Load>> built = new HashMap<>();
        for (int i = 0; i < skin.length; i++) {
            for (Vector3f p : skin[i]) {
                for (int k = 0; k < 7; k++) {
                    float x = k == 1 ? NEAR : k == 2 ? -NEAR : 0, y = k == 3 ? NEAR : k == 4 ? -NEAR : 0, z = k == 5 ? NEAR : k == 6 ? -NEAR : 0;
                    List<Load> there = built.computeIfAbsent(voxel(p.x + x, p.y + y, p.z + z), at -> new ArrayList<>(1));
                    if (!there.contains(of[i])) {
                        there.add(of[i]);
                    }
                }
            }
        }
        return built;
    }

    /** Gives an arm's keys their shoulders: the shortest way on which it goes through nothing. */
    private void hang(int side, Map<Long, List<Load>> built) {
        List<Key> keys = arms.get(side), fine = new ArrayList<>();
        fine.add(keys.getFirst());
        for (int k = 1; k < keys.size(); k++) {
            Key a = keys.get(k - 1), b = keys.get(k);
            int steps = a.at.equals(b.at) ? 1 : STEPS;
            for (int i = 1; i <= steps; i++) {
                float t = (float) i / steps, s = ease(t);
                fine.add(new Key(Mth.lerp(t, a.time, b.time), new Vector3f(a.at).lerp(b.at, s), Mth.lerp(s, a.angle, b.angle), null));
            }
        }
        int places = ACROSS * DOWN, n = fine.size();
        Vector3f home = keys.getFirst().shoulder;
        Vector3f[] place = new Vector3f[places];
        for (int p = 0; p < places; p++) {
            float out = Mth.lerp((float) (p / DOWN) / (ACROSS - 1), INNER, OUTER);
            place[p] = new Vector3f(MID + (side == 0 ? out : -out), Mth.lerp((float) (p % DOWN) / (DOWN - 1), RAILS - HANG, LOW), 0);
        }
        float[] cost = new float[places];
        for (int p = 0; p < places; p++) {
            cost[p] = place[p].distanceSquared(home) * 20;
        }
        int[][] came = new int[n][places];
        for (int k = 1; k < n; k++) {
            Key key = fine.get(k);
            Load own = load(side, key.time - 1e-4F);
            float z = bridge(key.time);
            float[] next = new float[places];
            for (int p = 0; p < places; p++) {
                float best = Float.MAX_VALUE;
                for (int q = 0; q < places; q++) {
                    float c = cost[q] + 4 * place[p].distanceSquared(place[q]);
                    if (c < best) {
                        best = c;
                        came[k][p] = q;
                    }
                }
                next[p] = best + effort(place[p], key, own, z, built);
            }
            cost = next;
        }
        int at = 0;
        for (int p = 0; p < places; p++) {
            if (cost[p] + place[p].distanceSquared(home) * 20 < cost[at] + place[at].distanceSquared(home) * 20) {
                at = p;
            }
        }
        Vector3f[] way = new Vector3f[n];
        for (int k = n - 1; k > 0; k--) {
            way[k] = place[at];
            at = came[k][at];
        }
        way[0] = way[n - 1] = home;
        for (int pass = 0; pass < 2; pass++) {
            Vector3f[] rough = way.clone();
            for (int k = 1; k < n - 1; k++) {
                way[k] = new Vector3f(rough[k]).mul(2).add(rough[k - 1]).add(rough[k + 1]).div(4);
            }
        }
        keys.clear();
        for (int k = 0; k < n; k++) {
            Key key = fine.get(k);
            keys.add(new Key(key.time, key.at, key.angle, way[k]));
        }
    }

    /** Of holding the tool so from there. */
    private float effort(Vector3f shoulder, Key key, @Nullable Load own, float z, Map<Long, List<Load>> built) {
        Vector3f wrist = new Tool(shoulder, key.at, key.angle).wrist();
        float d = shoulder.distance(wrist), cost = 0.3F * Math.abs(d / REACH - 0.75F) + 0.03F * (RAILS - HANG - shoulder.y);
        if (d > 0.96F * REACH || d < 0.25F * REACH) {
            cost += 1000;
        }
        Vector3f elbow = elbow(shoulder, wrist), p = new Vector3f();
        for (int i = 0; i <= 32; i++) {
            if (i <= 16) {
                shoulder.lerp(elbow, i / 16F, p);
            } else {
                elbow.lerp(wrist, (i - 16) / 16F, p);
            }
            boolean hit = solid(p.x - THICK, p.y) || solid(p.x + THICK, p.y) || solid(p.x, p.y - THICK) || solid(p.x, p.y + THICK) || stand(p.x, p.y, p.z + z, THICK);
            for (Load load : built.getOrDefault(voxel(p.x, p.y, p.z + z), List.of())) {
                hit |= load != own && load.from + SEATED * load.span <= key.time;
            }
            cost += hit ? 20 : 0;
        }
        return cost;
    }

    /** At a frame, where the hall is narrowest. */
    static boolean solid(float x, float y) {
        int column = Mth.floor(x), row = Mth.floor(y);
        if (column < 0 || column >= MissileBuildingStructure.WIDTH || row >= MissileBuildingStructure.HEIGHT) {
            return false;
        }
        char block = row < 0 ? MissileBuildingStructure.FLOOR : MissileBuildingStructure.SLICES[0][row].charAt(column);
        return block != MissileBuildingStructure.OPEN && block != MissileBuildingStructure.CRANE_PATH;
    }

    /** As {@link AircraftHall} bends the arm: up and away. */
    static Vector3f elbow(Vector3f shoulder, Vector3f wrist) {
        Vector3f to = new Vector3f(wrist).sub(shoulder);
        float flat = (float) Math.hypot(to.x, to.z), d = Mth.clamp(to.length(), 0.6F * SIZE, REACH);
        float upper = (float) (Math.atan2(flat, -to.y) + Math.acos(Mth.clamp((UPPER * UPPER + d * d - FORE * FORE) / (2 * UPPER * d), -1, 1)));
        float out = flat < 1e-4F ? 0 : UPPER * Mth.sin(upper) / flat;
        return new Vector3f(to.x * out, -UPPER * Mth.cos(upper), to.z * out).add(shoulder);
    }

    private float bridge(float progress) {
        float[] before = bridge.getFirst();
        for (float[] key : bridge) {
            if (key[0] > progress) {
                return Mth.lerp(ease((progress - before[0]) / (key[0] - before[0])), before[1], key[1]);
            }
            before = key;
        }
        return before[1];
    }

    Crane crane(float progress) {
        float z = bridge(progress);
        return new Crane(z, new Tool[]{tool(0, progress, z), tool(1, progress, z)});
    }

    private Tool tool(int side, float progress, float z) {
        List<Key> keys = arms.get(side);
        Key a = keys.getFirst(), b = a;
        for (Key key : keys) {
            a = b;
            b = key;
            if (key.time > progress) {
                break;
            }
        }
        float s = b.time <= progress ? 1 : Mth.clamp((progress - a.time) / (b.time - a.time), 0, 1);
        return new Tool(new Vector3f(a.shoulder).lerp(b.shoulder, s).add(0, 0, z), new Vector3f(a.at).lerp(b.at, s).add(0, 0, z),
                Mth.lerp(s, a.angle, b.angle));
    }

    boolean there(int part, float progress) {
        return progress >= of[part].from + SEATED * of[part].span;
    }

    private @Nullable Load load(int side, float progress) {
        for (Load load : of) {
            if (load.side == side && progress >= load.from && progress < load.from + load.span) {
                return load;
            }
        }
        return null;
    }

    /** What the arm of this side holds, or is about to; empty = nothing. */
    List<Integer> held(int side, float progress) {
        Load load = load(side, progress);
        return load == null ? List.of() : load.parts;
    }

    /** {@code out}: where a part is, from its place; zero = not there yet. */
    Matrix4f place(int part, float progress, Matrix4f out) {
        Load load = of[part];
        float t = (progress - load.from) / load.span;
        if (t >= SEATED) {
            return out.identity();
        }
        if (t <= SHOWN) {
            return out.scaling(0);
        }
        Tool tool = tool(load.side, t < FETCH ? load.from + FETCH * load.span : progress, bridge(progress));
        float raised = wide ? RAISED : GRIP;
        float size = t < FETCH ? load.small * ease((t - SHOWN) / (FETCH - SHOWN)) : Mth.lerp(ease((t - raised) / (OVER - raised)), load.small, 1);
        return out.translation(tool.at).rotateZ(tool.angle - load.angle).scale(Math.max(size, 1e-3F)).translate(-load.grip.x, -load.grip.y, -load.grip.z);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
