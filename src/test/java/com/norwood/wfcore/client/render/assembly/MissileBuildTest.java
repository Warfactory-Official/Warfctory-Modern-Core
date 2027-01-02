package com.norwood.wfcore.client.render.assembly;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wf.combinedassault.render.gem.shard.ShardCut;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.gltf.GltfAnimation;
import com.wf.gemrender.gltf.GltfPose;
import com.wf.gemrender.gltf.NodeSpin;
import com.wf.gemrender.gltf.PoseDriver;
import com.wf.gemrender.rig.RigBuilder;
import com.wf.gemrender.rig.RigGeometry;
import dev.engine_room.flywheel.lib.material.SimpleMaterial;
import com.norwood.wfcore.common.machine.MissileBuildingStructure;
import com.norwood.wfcore.common.machine.MissileFactoryMachine;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Mth;
import net.neoforged.fml.loading.LoadingModList;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** wflib's airframes, cut and put together. {@code -Dmissile.sheets=dir}: pictures of it. */
class MissileBuildTest {

    private static final int TICKS = 1200;
    private static final float[] STAGES = {0.02F, 0.06F, 0.3F, 0.325F, 0.5F, 0.86F, 0.95F};

    @BeforeAll
    static void boot() {
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @ParameterizedTest
    @ValueSource(strings = {"missile_v2", "missile_strong", "missilebooster", "missileneon", "missile_atlas", "missile_stealth", "missilecarrier",
            "missile_huge", "missile_cluster", "missile_micro_emp", "missile_abm", "missile_atgm", "shahed_body"})
    void goesTogetherInTheHall(String id) throws IOException {
        JsonObject json = JsonParser.parseString(new String(read("models/entity/missiles/" + id + ".json"), StandardCharsets.UTF_8)).getAsJsonObject();
        List<PoseDriver> folds = new ArrayList<>();
        GemRenderGltfModel model = model(json, folds);
        Matrix4f[] pose = model.restPalette();
        if (!folds.isEmpty()) {
            GltfPose.evaluate(model.layout(), GltfAnimation.procedural("stow", 1, folds.toArray(PoseDriver[]::new)), 1, pose);
        }
        MissileBuild.Cut cut = MissileBuild.cut(model, pose, TICKS);
        assertNotNull(cut, "nothing cut");
        ShardCut shards = cut.shards();
        MissilePlan plan = cut.plan();
        int n = shards.shards.length;

        float[] areas = new float[n];
        Vector3f lo = new Vector3f(Float.MAX_VALUE), hi = new Vector3f(-Float.MAX_VALUE);
        for (int i = 0; i < n; i++) {
            areas[i] = shards.shards[i].area();
            for (Vector3f p : shards.touch.points[i]) {
                lo.min(p);
                hi.max(p);
            }
        }
        Arrays.sort(areas);
        int loose = loose(shards, plan);
        System.out.printf("CUT %s: %.2f wide %.2f long | %d plates, %d rings, %d hinged | m2 %.3f..%.3f..%.3f | %d come loose%n", id, hi.x - lo.x, hi.y - lo.y, n,
                plan.rings, folds.size(), areas[0], areas[n / 2], areas[n - 1], loose);

        Matrix4f at = new Matrix4f();
        for (int i = 0; i < n; i++) {
            plan.place(i, 0, at);
            assertEquals(0, at.determinant3x3(), "there before it began");
            for (float whole : new float[]{MissilePlan.WHOLE, 1}) {
                assertTrue(plan.place(i, whole + 1e-4F, at).equals(new Matrix4f(), 1e-3F), "not in its place at " + whole);
            }
        }
        arms(cut);
        rests(cut);
        bears(id, json, cut);
        for (float progress = 0.01F; progress <= 1; progress += 0.01F) {
            clear(cut, progress);
        }
        swings(cut);
        if (System.getProperty("missile.sheets") != null) {
            sheet(id, cut);
        }
    }

    /** Nothing in a block of the hall, on its way or in its place. */
    private static void clear(MissileBuild.Cut cut, float progress) {
        Matrix4f place = new Matrix4f();
        for (int i = 0; i < cut.shards().shards.length; i++) {
            if (!inHall(cut, i, progress, place)) {
                continue;
            }
            for (Vector3f point : cut.shards().touch.points[i]) {
                Vector3f p = place.transformPosition(new Vector3f(point));
                int column = (int) Math.floor(p.x), row = (int) Math.floor(p.y), slice = (int) Math.floor(p.z);
                assertTrue(slice >= 0 && slice < MissileBuildingStructure.LENGTH, "out of the hall: " + p);
                char block = row < 0 || row >= MissileBuildingStructure.HEIGHT || column < 0 || column >= MissileBuildingStructure.WIDTH ? '?' :
                        MissileBuildingStructure.SLICES[slice][row].charAt(column);
                assertTrue(block == MissileBuildingStructure.OPEN || block == MissileBuildingStructure.CRANE_PATH,
                        "in '" + block + "' at " + p + ", progress " + progress);
            }
        }
    }

    /** Onto a car anywhere in the lane: clear of the hall, the arms at rest and the crane, and never sideways while in its stands. */
    private static void swings(MissileBuild.Cut cut) {
        Vector3f top = cut.top();
        float half = 0;
        List<Vector3f> skin = new ArrayList<>();
        for (Vector3f[] part : cut.shards().touch.points) {
            for (Vector3f p : part) {
                skin.add(cut.lying().transformPosition(new Vector3f(p)));
                half = Math.max(half, Math.abs(skin.getLast().z - MissileBuildingStructure.LENGTH / 2F));
            }
        }
        float[] stations = half > 4.5F ? new float[]{0} : new float[]{-4.25F, 4.25F};
        int hall = 0, arms = 0, stands = 0;
        float roof = Float.MAX_VALUE, fast = 0;
        String where = "";
        for (float station : stations) {
            for (float off = -3; off <= 3; off += 3) {
                Vector3f to = new Vector3f((float) MissileBuildingStructure.TRACK, half > 4.5F ? 4.21F : 3.91F, MissileBuildingStructure.LENGTH / 2F + station + off);
                Vector3f before = MissileHoist.at(0, top, to).magnet();
                for (int tick = 0; tick <= MissileFactoryMachine.HAND_OFF; tick += 2) {
                    MissileHoist hoist = MissileHoist.at(tick, top, to);
                    fast = Math.max(fast, hoist.magnet().distance(before) / 2);
                    before = hoist.magnet();
                    Vector3f load = hoist.load();
                    for (Vector3f point : skin) {
                        Vector3f p = new Vector3f(point).add(load);
                        roof = Math.min(roof, MissilePlan.RAILS - 0.98F - p.y);
                        int column = Mth.floor(p.x), row = Mth.floor(p.y), slice = Mth.floor(p.z);
                        char block = slice < 0 || slice >= MissileBuildingStructure.LENGTH ? '?' : MissileBuildingStructure.SLICES[slice][row].charAt(column);
                        if (block != MissileBuildingStructure.OPEN && block != MissileBuildingStructure.CRANE_PATH) {
                            hall++;
                            where = "in '" + block + "' at " + p + ", tick " + tick + " to " + to;
                        }
                        for (int side = 0; side < 2; side++) {
                            MissilePlan.Tool rest = MissilePlan.resting(side);
                            if (Math.abs(p.z - MissilePlan.PARK) < 1 && Math.abs(p.x - rest.shoulder().x) < 1) {
                                arms++;
                                where = "in arm " + side + " at " + p + ", tick " + tick + " to " + to;
                            }
                        }
                        for (MissileStand stand : cut.plan().stands) {
                            if (stand.solid(p.x, p.y, p.z, -0.04F)) {
                                stands++;
                                where = "in a stand at " + p + ", tick " + tick + " to " + to;
                            }
                        }
                    }
                }
                Vector3f down = MissileHoist.at(MissileFactoryMachine.SET_DOWN, top, to).load();
                assertTrue(down.add(top.x, MissileBuild.HEIGHT, MissileBuildingStructure.LENGTH / 2F).equals(to, 1e-3F), "set down at " + down);
            }
        }
        System.out.printf("HOIST half %.2f top %.2f | under the trolley %.2f, %.2f blocks a tick; hall %d, arms %d, stands %d %s%n", half, top.y, roof, fast, hall, arms, stands, where);
        assertEquals(0, hall + arms + stands, where);
        float body = 0;
        for (Vector3f p : skin) {
            if (Math.abs(p.x - top.x) < 0.3F && Math.abs(p.z - top.z) < 1.5F) {
                body = Math.max(body, p.y);
            }
        }
        assertEquals(body, top.y, 0.15F, "magnet in the missile, or over it");
        assertTrue(roof > 0, "into the trolley by " + -roof);
    }

    /** {@code out}: a part's model coordinates -> hall coordinates; false = not there yet. */
    private static boolean inHall(MissileBuild.Cut cut, int part, float progress, Matrix4f out) {
        cut.plan().place(part, progress, out);
        boolean there = out.determinant3x3() > 1e-6F;
        out.mul(cut.lying());
        return there;
    }

    /** They reach, and go through neither the hall nor the missile; what they hold stays in hand. */
    private static void arms(MissileBuild.Cut cut) {
        MissilePlan plan = cut.plan();
        Map<Long, Integer> skin = new HashMap<>();
        for (int i = 0; i < cut.shards().shards.length; i++) {
            for (Vector3f p : cut.shards().touch.points[i]) {
                int part = i;
                skin.merge(voxel(cut.lying().transformPosition(new Vector3f(p))), i, (a, b) -> plan.there(a, arrival(plan, part)) ? a : part);
            }
        }
        int hall = 0, missile = 0, posts = 0, steps = 2000;
        float far = 0, fast = 0;
        String where = "";
        MissilePlan.Crane before = plan.crane(0);
        for (int step = 0; step <= steps; step++) {
            float progress = (float) step / steps;
            MissilePlan.Crane crane = plan.crane(progress);
            for (int side = 0; side < 2; side++) {
                MissilePlan.Tool tool = crane.arms()[side];
                Vector3f shoulder = tool.shoulder(), wrist = tool.wrist(), elbow = MissilePlan.elbow(shoulder, wrist);
                far = Math.max(far, shoulder.distance(wrist));
                fast = Math.max(fast, tool.at().distance(before.arms()[side].at()) * steps / TICKS);
                assertEquals(crane.z(), shoulder.z, 1e-4F, "shoulder off the bridge");
                List<Integer> held = plan.held(side, progress);
                for (int k = 0; k <= 30; k++) {
                    Vector3f p = k <= 15 ? new Vector3f(shoulder).lerp(elbow, k / 15F) : new Vector3f(elbow).lerp(wrist, (k - 15) / 15F);
                    if (MissilePlan.solid(p.x - 0.1F, p.y) || MissilePlan.solid(p.x + 0.1F, p.y) || MissilePlan.solid(p.x, p.y - 0.1F) || MissilePlan.solid(p.x, p.y + 0.1F)) {
                        hall++;
                        where = "hall: arm " + side + " at " + progress + " " + p + "; " + tool;
                    }
                    for (MissileStand stand : plan.stands) {
                        if (stand.solid(p.x, p.y, p.z, 0.08F)) {
                            posts++;
                            where = "stand: arm " + side + " at " + progress + " " + p + "; " + tool;
                        }
                    }
                    Integer hit = skin.get(voxel(p));
                    if (hit != null && !held.contains(hit) && plan.there(hit, progress)) {
                        missile++;
                        where = "missile: arm " + side + " at " + progress + " " + p + "; " + tool;
                    }
                }
            }
            before = crane;
        }
        System.out.printf("ARMS reach %.2f of %.2f, %.2f blocks a tick; samples in the hall %d, in the missile %d, in the stands %d; %s%n", far, MissilePlan.REACH, fast, hall, missile, posts, where);
        assertTrue(far <= MissilePlan.REACH, "out of reach: " + far);
        assertEquals(0, hall + missile + posts, where);
        for (int side = 0; side < 2; side++) {
            MissilePlan.Tool rest = MissilePlan.resting(side);
            for (float end : new float[]{0, 1}) {
                assertTrue(plan.crane(end).arms()[side].at().equals(rest.at(), 1e-3F) && plan.crane(end).arms()[side].shoulder().equals(rest.shoulder(), 1e-3F), "not at rest at " + end);
            }
        }
    }

    /** On its stands, and through them neither when whole nor on the way. */
    private static void rests(MissileBuild.Cut cut) {
        MissilePlan plan = cut.plan();
        StringBuilder out = new StringBuilder();
        int worst = 0;
        Matrix4f place = new Matrix4f();
        for (MissileStand stand : plan.stands) {
            float gap = Float.MAX_VALUE, first = 1;
            int whole = 0, way = 0;
            String where = "";
            for (int step = 1; step <= 400; step++) {
                float progress = step / 400F;
                int in = 0;
                for (int i = 0; i < cut.shards().shards.length; i++) {
                    if (!inHall(cut, i, progress, place)) {
                        continue;
                    }
                    for (Vector3f point : cut.shards().touch.points[i]) {
                        Vector3f p = place.transformPosition(new Vector3f(point));
                        boolean hit = stand.solid(p.x, p.y, p.z, -0.04F);
                        in += hit ? 1 : 0;
                        if (hit && !plan.there(i, progress)) {
                            where = progress + " " + p;
                        }
                        if (plan.there(i, progress) && Math.abs(stand.gap(p)) < 0.03F) {
                            first = Math.min(first, progress);
                        }
                        if (step == 400 && stand.gap(p) < Math.abs(gap)) {
                            gap = stand.gap(p);
                        }
                    }
                }
                whole = in;
                way = Math.max(way, in);
            }
            worst = Math.max(worst, way);
            out.append(String.format("| %s z %.2f size %.2f saddle %.2f spread %.2f gap %.3f from %.2f in %d, on the way %d %s ", stand.tall() ? "tall" : "low", stand.z(),
                    stand.size(), stand.saddle(), stand.spread(), gap, first, whole, way, where));
            assertTrue(Math.abs(gap) < 0.04F, "not on its stand: " + out);
        }
        System.out.println("STANDS " + out);
        assertTrue(!plan.stands.isEmpty(), "no stand");
        assertEquals(0, worst, out.toString());
    }

    /** All of its surface, not only the points its parts are known by: clear of the stands but for the pads under it. */
    private static void bears(String id, JsonObject json, MissileBuild.Cut cut) throws IOException {
        List<float[]> meshes = obj(json.get(json.has("flight_model") && !json.has("hinges") ? "flight_model" : "model").getAsString()).values().stream().map(RigGeometry::positions).toList();
        Vector3f lo = new Vector3f(Float.MAX_VALUE), hi = new Vector3f(-Float.MAX_VALUE);
        for (float[] mesh : meshes) {
            for (int i = 0; i < mesh.length; i += 3) {
                lo.min(new Vector3f(mesh[i], mesh[i + 1], mesh[i + 2]));
                hi.max(new Vector3f(mesh[i], mesh[i + 1], mesh[i + 2]));
            }
        }
        Vector3f middle = lo.add(hi).div(2);
        Matrix4f lying = new Matrix4f().translation(cut.top().x, MissileBuild.HEIGHT, MissileBuildingStructure.LENGTH / 2F).rotateX(Mth.HALF_PI)
                .translate(-middle.x, -middle.y, -middle.z);
        StringBuilder out = new StringBuilder();
        int worst = 0;
        for (MissileStand stand : cut.plan().stands) {
            int in = 0, on = 0;
            float deep = 0;
            for (float[] mesh : meshes) {
                for (int i = 0; i < mesh.length; i += 9) {
                    Vector3f a = lying.transformPosition(new Vector3f(mesh[i], mesh[i + 1], mesh[i + 2]));
                    Vector3f b = lying.transformPosition(new Vector3f(mesh[i + 3], mesh[i + 4], mesh[i + 5])).sub(a);
                    Vector3f c = lying.transformPosition(new Vector3f(mesh[i + 6], mesh[i + 7], mesh[i + 8])).sub(a);
                    int n = 1 + (int) (Math.max(b.length(), Math.max(c.length(), b.distance(c))) / 0.04F);
                    for (int u = 0; u <= n; u++) {
                        for (int v = 0; v <= n - u; v++) {
                            Vector3f p = new Vector3f(a).fma((float) u / n, b).fma((float) v / n, c);
                            on += stand.solid(p.x, p.y, p.z, 0.03F) ? 1 : 0;
                            for (float room = -0.04F; stand.solid(p.x, p.y, p.z, room) && room > -0.2F; room -= 0.02F) {
                                in += room == -0.04F ? 1 : 0;
                                deep = Math.max(deep, -room);
                            }
                        }
                    }
                }
            }
            worst = Math.max(worst, in);
            out.append(String.format("| z %.2f: %d on it, %d in, %.2f deep ", stand.z(), on, in, deep));
            assertTrue(on > 0, "touches nothing: " + out);
        }
        System.out.println("MESH " + id + " " + out);
        assertEquals(0, worst, out.toString());
    }

    private static long voxel(Vector3f p) {
        return BlockPos.asLong((int) Math.floor(p.x * 8), (int) Math.floor(p.y * 8), (int) Math.floor(p.z * 8));
    }

    @Test
    void theNosePointsDownTheHall() {
        for (Direction along : Direction.Plane.HORIZONTAL) {
            Matrix4f at = MissileLine.hall(along).rotateX(Mth.HALF_PI);
            Vector3f nose = at.transformDirection(new Vector3f(0, 1, 0));
            assertTrue(nose.equals(along.step(), 1e-4F), along + ": " + nose);
            assertTrue(at.transformDirection(new Vector3f(0, 0, -1)).equals(new Vector3f(0, 1, 0), 1e-4F), "on its back");
            // MissileFactoryMachine.cell
            Direction side = along.getClockWise();
            Vector3f cell = new Vector3f(along.step()).mul(7).add(new Vector3f(side.step()).mul(MissileBuildingStructure.WIDTH - 1 - 2)).add(0, 3, 0);
            assertTrue(MissileLine.hall(along).transformPosition(new Vector3f(2.5F, 4, 7.5F)).equals(cell, 1e-4F), along + ": another cell");
        }
    }

    /** Parts that touch nothing that is there, or comes on with them. */
    private static int loose(ShardCut shards, MissilePlan plan) {
        int loose = 0;
        for (int i = 0; i < shards.shards.length; i++) {
            float own = arrival(plan, i);
            loose += Arrays.stream(shards.touch.near[i]).anyMatch(k -> arrival(plan, k) <= own) ? 0 : 1;
        }
        return loose;
    }

    private static float arrival(MissilePlan plan, int part) {
        float lo = 0, hi = 1;
        for (int k = 0; k < 20; k++) {
            float mid = (lo + hi) / 2;
            if (plan.there(part, mid)) {
                hi = mid;
            } else {
                lo = mid;
            }
        }
        return hi;
    }

    /** The hall from its open side, a stage below the other. */
    private static void sheet(String id, MissileBuild.Cut cut) throws IOException {
        int scale = 40, wide = scale * (MissileBuildingStructure.LENGTH + 4), high = scale * (MissileBuildingStructure.HEIGHT + 2);
        BufferedImage out = new BufferedImage(wide, high * STAGES.length, BufferedImage.TYPE_INT_RGB);
        Matrix4f eye = new Matrix4f().rotateX(0.2F).rotateY(Mth.HALF_PI - 0.15F).translate(-MissilePlan.MID, -3, -MissileBuildingStructure.LENGTH / 2F);
        for (int s = 0; s < STAGES.length; s++) {
            float[] depth = new float[wide * high];
            Arrays.fill(depth, -Float.MAX_VALUE);
            int top = s * high;
            for (int z = 0; z < MissileBuildingStructure.LENGTH; z++) {
                for (int y = 0; y < MissileBuildingStructure.HEIGHT; y++) {
                    for (int x = 6; x < MissileBuildingStructure.WIDTH; x++) {
                        char block = MissileBuildingStructure.SLICES[z][y].charAt(x);
                        if (block != MissileBuildingStructure.OPEN && block != MissileBuildingStructure.CRANE_PATH) {
                            int grey = 50 + 8 * ("FHPWCDBRS".indexOf(block));
                            for (float a = 0; a < 1; a += 0.1F) {
                                for (float b = 0; b < 1; b += 0.1F) {
                                    dot(out, depth, top, high, scale, 3, eye.transformPosition(new Vector3f(x, y + a, z + b)), new Color(grey, grey, grey + 10).getRGB());
                                    dot(out, depth, top, high, scale, 3, eye.transformPosition(new Vector3f(x + a, y + 1, z + b)), new Color(grey + 15, grey + 15, grey + 25).getRGB());
                                }
                            }
                        }
                    }
                }
            }
            for (MissilePlan.Tool tool : cut.plan().crane(STAGES[s]).arms()) {
                Vector3f elbow = MissilePlan.elbow(tool.shoulder(), tool.wrist());
                Vector3f[] joints = {new Vector3f(tool.shoulder().x, MissilePlan.RAILS, tool.shoulder().z), tool.shoulder(), elbow, tool.wrist(), tool.at()};
                for (int k = 0; k < 4; k++) {
                    for (float f = 0; f < 1; f += 0.01F) {
                        dot(out, depth, top, high, scale, k == 3 ? 3 : 6, eye.transformPosition(new Vector3f(joints[k]).lerp(joints[k + 1], f)), k == 0 ? 0xA0A0A0 : 0xFFB000);
                    }
                }
            }
            for (MissileStand stand : cut.plan().stands) {
                for (float x = -1; x <= 1; x += 0.04F) {
                    for (float y = 1; y < 3; y += 0.04F) {
                        for (float z = -0.5F; z <= 0.5F; z += 0.04F) {
                            if (stand.solid(stand.x() + x, y, stand.z() + z, 0)) {
                                dot(out, depth, top, high, scale, 1, eye.transformPosition(new Vector3f(stand.x() + x, y, stand.z() + z)), 0xC07010);
                            }
                        }
                    }
                }
            }
            Matrix4f place = new Matrix4f();
            for (int i = 0; i < cut.shards().shards.length; i++) {
                if (inHall(cut, i, STAGES[s], place)) {
                    for (Vector3f point : cut.shards().touch.points[i]) {
                        dot(out, depth, top, high, scale, 2, eye.transformPosition(place.transformPosition(new Vector3f(point))), Color.HSBtoRGB(i * 0.381966F, 0.55F, 1));
                    }
                }
            }
        }
        File dir = new File(System.getProperty("missile.sheets"));
        dir.mkdirs();
        ImageIO.write(out, "png", new File(dir, id + ".png"));
    }

    private static void dot(BufferedImage out, float[] depth, int top, int high, int scale, int r, Vector3f p, int colour) {
        int wide = out.getWidth(), x = (int) (wide / 2F + p.x * scale), y = (int) (high / 2F - p.y * scale);
        for (int px = Math.max(0, x - r); px <= Math.min(wide - 1, x + r); px++) {
            for (int py = Math.max(0, y - r); py <= Math.min(high - 1, y + r); py++) {
                if (p.z > depth[py * wide + px]) {
                    depth[py * wide + px] = p.z;
                    out.setRGB(px, top + py, colour);
                }
            }
        }
    }

    /** As wflib's MissileRigs, whose loader needs a running client. */
    private static GemRenderGltfModel model(JsonObject json, List<PoseDriver> folds) throws IOException {
        boolean flies = json.has("flight_model");
        Map<String, RigGeometry> parts = obj(json.get(flies ? "flight_model" : "model").getAsString());
        RigBuilder rig = new RigBuilder("test");
        int body = rig.bone(MissileBuild.BODY, RigBuilder.ROOT, 0, 0, 0);
        List<JsonObject> hinges = new ArrayList<>();
        List<Integer> bones = new ArrayList<>();
        if (flies && json.has("hinges")) {
            json.getAsJsonArray("hinges").forEach(h -> hinges.add(h.getAsJsonObject()));
        }
        for (JsonObject hinge : hinges) {
            JsonArray p = hinge.getAsJsonArray("pivot");
            bones.add(rig.bone(hinge.get("part").getAsString(), body, p.get(0).getAsFloat(), p.get(1).getAsFloat(), p.get(2).getAsFloat()));
        }
        for (int i = 0; i < bones.size(); i++) {
            JsonArray a = hinges.get(i).getAsJsonArray("axis");
            String part = hinges.get(i).get("part").getAsString();
            rig.attach(bones.get(i), parts, part);
            parts.remove(part);
            folds.add(NodeSpin.about(rig.table(), bones.get(i), a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat(),
                    hinges.get(i).get("degrees").getAsFloat() / 360));
        }
        rig.attachAll(body, parts, null);
        return rig.build(SimpleMaterial.builder().build(), Map.of());
    }

    private static Map<String, RigGeometry> obj(String id) throws IOException {
        List<float[]> v = new ArrayList<>(), vt = new ArrayList<>(), vn = new ArrayList<>();
        Map<String, List<int[]>> groups = new LinkedHashMap<>();
        List<int[]> corners = groups.computeIfAbsent("default", k -> new ArrayList<>());
        for (String line : new String(read(id.substring(id.indexOf(':') + 1)), StandardCharsets.UTF_8).split("\n")) {
            String[] w = line.trim().split("\\s+");
            switch (w[0]) {
                case "v" -> v.add(floats(w));
                case "vt" -> vt.add(floats(w));
                case "vn" -> vn.add(floats(w));
                case "o", "g" -> corners = groups.computeIfAbsent(w.length > 1 ? w[1] : "default", k -> new ArrayList<>());
                case "f" -> {
                    for (int k = 2; k + 1 < w.length; k++) {
                        for (String corner : new String[]{w[1], w[k], w[k + 1]}) {
                            String[] at = corner.split("/");
                            corners.add(new int[]{Integer.parseInt(at[0]) - 1, at.length > 1 && !at[1].isEmpty() ? Integer.parseInt(at[1]) - 1 : -1,
                                    at.length > 2 ? Integer.parseInt(at[2]) - 1 : -1});
                        }
                    }
                }
                default -> {}
            }
        }
        Map<String, RigGeometry> out = new LinkedHashMap<>();
        groups.forEach((name, of) -> {
            if (of.isEmpty()) {
                return;
            }
            int n = of.size();
            float[] p = new float[3 * n], normal = new float[3 * n], uv = new float[2 * n];
            int[] index = new int[n];
            for (int i = 0; i < n; i++) {
                int[] c = of.get(i);
                System.arraycopy(v.get(c[0]), 0, p, 3 * i, 3);
                System.arraycopy(c[2] < 0 ? new float[]{0, 1, 0} : vn.get(c[2]), 0, normal, 3 * i, 3);
                System.arraycopy(c[1] < 0 ? new float[2] : vt.get(c[1]), 0, uv, 2 * i, 2);
                index[i] = i;
            }
            out.put(name, new RigGeometry(p, normal, uv, index));
        });
        return out;
    }

    private static float[] floats(String[] w) {
        float[] out = new float[w.length - 1];
        for (int i = 0; i < out.length; i++) {
            out[i] = Float.parseFloat(w[i + 1]);
        }
        return out;
    }

    private static byte[] read(String path) throws IOException {
        try (InputStream in = MissileBuildTest.class.getResourceAsStream("/assets/wflib/" + path)) {
            assertNotNull(in, path);
            return in.readAllBytes();
        }
    }
}
