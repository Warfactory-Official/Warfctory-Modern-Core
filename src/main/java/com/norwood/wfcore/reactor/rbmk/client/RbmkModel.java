package com.norwood.wfcore.reactor.rbmk.client;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.reactor.rbmk.RbmkMachine;
import com.norwood.wfcore.reactor.rbmk.RbmkShape;
import com.wf.gemrender.direct.DirectRenderer;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** One mesh per reactor, put together from the parts of the kit by what stands next to each block. */
final class RbmkModel {

    private static final MeshKit KIT = new MeshKit(WFCore.id("model/reactor/rbmk_kit.glb"));
    private static final int VARIANTS = 4, POST_EVERY = 3, DRUM_LEAST = 3;
    /** Outwards by quarter turns of a part: front, right, back, left. */
    private static final int[] DX = { 0, 1, 0, -1 }, DZ = { -1, 0, 1, 0 };

    private record Built(MeshKit.Parts parts, RbmkShape shape, GemRenderGltfModel mesh) {}

    private static final Map<RbmkMachine, Built> BUILT = new WeakHashMap<>();

    private final RbmkShape shape;
    private final MeshKit.Parts.Assembly mesh;

    private RbmkModel(RbmkShape shape, MeshKit.Parts.Assembly mesh) {
        this.shape = shape;
        this.mesh = mesh;
    }

    /** @param pose x along the first row, z away from the front, origin = middle of the floor of position 0 */
    static void draw(RbmkMachine machine, Matrix4f pose, int light) {
        MeshKit.Parts kit = KIT.parts();
        if (kit == null) return;
        Built built = BUILT.get(machine);
        if (built == null || built.parts != kit || built.shape != machine.shape()) {
            BUILT.entrySet().removeIf(entry -> {
                if (entry.getKey() != machine && !entry.getKey().isRemoved()) return false;
                DirectRenderer.release(entry.getValue().mesh);
                return true;
            });
            built = new Built(kit, machine.shape(), kit.build("rbmk", assembly -> new RbmkModel(machine.shape(), assembly).build()));
            BUILT.put(machine, built);
        }
        kit.draw(built.mesh, pose, light, 0xFFFFFFFF);
    }

    /** @param name kit part */
    static void part(String name, Matrix4f pose, int light) {
        MeshKit.Parts kit = KIT.parts();
        if (kit == null) return;
        kit.draw(kit.part(name), pose, light, 0xFFFFFFFF);
    }

    /** Whole numbers only: seams stay closed. */
    private void put(String part, int x, int z, int turn) {
        int cos = (turn & 1) == 1 ? 0 : 1 - (turn & 2), sin = (turn & 1) == 0 ? 0 : 1 - (turn & 2);
        mesh.put(part, new Matrix4f(cos, 0, sin, 0, 0, 1, 0, 0, -sin, 0, cos, 0, x, 0, z, 1));
    }

    private boolean outside(int x, int z) {
        return !shape.column(x, z) && !shape.wall(x, z);
    }

    private void build() {
        Set<Long> drums = drums();
        for (int z = -1; z <= shape.deep; z++) {
            for (int x = -1; x <= shape.wide; x++) {
                if (shape.column(x, z)) put("cap_" + shape.type(x, z), x, z, 0);
                else if (shape.wall(x, z)) wall(x, z, drums);
            }
        }
    }

    private static long key(int x, int z) {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    private void wall(int x, int z, Set<Long> drums) {
        put("rim", x, z, 0);
        int variant = Math.floorMod(x * 7 + z * 13 + x * z, VARIANTS), sides = 0;
        boolean[] out = new boolean[4], next = new boolean[4], column = new boolean[4];
        for (int t = 0; t < 4; t++) {
            out[t] = outside(x + DX[t], z + DZ[t]);
            next[t] = shape.wall(x + DX[t], z + DZ[t]);
            column[t] = shape.column(x + DX[t], z + DZ[t]);
            if (out[t]) sides++;
        }
        for (int t = 0; t < 4; t++) {
            int left = t + 3 & 3, right = t + 1 & 3;
            boolean leftCorner = !out[t] && !out[left] && outside(x + DX[t] + DX[left], z + DZ[t] + DZ[left]);
            boolean rightCorner = !out[t] && !out[right] && outside(x + DX[t] + DX[right], z + DZ[t] + DZ[right]);
            if (out[t]) put("wall_m" + variant, x, z, t);
            if (out[t] ? !out[left] : leftCorner) put("wall_l" + variant, x, z, t);
            if (out[t] ? !out[right] : rightCorner) put("wall_r" + variant, x, z, t);
            if (out[t] && out[left]) put("post_corner", x, z, t);
            if (column[t]) put("line", x, z, t + 2);
            if (column[t] || column[right] || shape.column(x + DX[t] + DX[right], z + DZ[t] + DZ[right])) put("line_corner", x, z, t + 3);
            if (out[t] && sides == 1 && !(shape.controller(x, z) && t == 0)) fitting(x, z, t);
        }
        if (drums.contains(key(x, z))) return;
        put("support", x, z, 0);
        int count = 0;
        for (boolean each : next) if (each) count++;
        for (int t = 0; t < 4; t++) {
            boolean bend = count == 2 && !next[t + 2 & 3];
            if (bend && next[t] && next[t + 1 & 3]) put("pipe_bend", x, z, t);
            if (!bend && next[t]) put("pipe_half", x, z, t);
        }
        if (count != 2) put("pipe_ball", x, z, 0);
    }

    private void fitting(int x, int z, int t) {
        if (t % 2 == 1) put((z & 1) == 0 ? "pump" : "copper", x, z, t);
        else if (Math.floorMod(x, POST_EVERY) == 0) put("post", x, z, t);
    }

    /** Places those along the straight stretches of both sides. */
    private Set<Long> drums() {
        Set<Long> taken = new HashSet<>();
        for (int x = -1; x <= shape.wide; x++) {
            for (int inward = -1; inward <= 1; inward += 2) {
                for (int z = 0; z < shape.deep; z++) {
                    int end = z;
                    while (shape.wall(x, end) && shape.column(x + inward, end) && !taken.contains(key(x, end))) end++;
                    if (end - z >= DRUM_LEAST) drum(x, z, end - 1, taken);
                    z = end;
                }
            }
        }
        return taken;
    }

    private void drum(int x, int from, int to, Set<Long> taken) {
        for (int z = from; z <= to; z++) {
            taken.add(key(x, z));
            put(z == from || z == to ? "drum_end" : "drum", x, z, z == to ? 2 : 0);
            if (z == from || z == to || to - from > 4 && z == (from + to) / 2) put("cradle", x, z, 0);
        }
        if (shape.wall(x, from - 1)) put("collar", x, from, 0);
        if (shape.wall(x, to + 1)) put("collar", x, to, 2);
    }
}
