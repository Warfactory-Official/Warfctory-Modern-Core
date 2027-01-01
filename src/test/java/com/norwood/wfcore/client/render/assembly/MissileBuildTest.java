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
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** wflib's airframes, cut and put together. {@code -Dmissile.sheets=dir}: pictures of it. */
class MissileBuildTest {

    private static final float[] STAGES = {0.05F, 0.2F, 0.4F, 0.6F, 0.78F, 0.88F, 1};

    @BeforeAll
    static void boot() {
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @ParameterizedTest
    @ValueSource(strings = {"missile_v2", "missile_strong", "missilebooster", "missileneon", "missile_atlas", "missile_stealth", "missilecarrier",
            "missile_huge", "missile_cluster", "missile_micro_emp", "missile_abm", "missile_atgm", "shahed_body"})
    void goesTogetherFromTheTailUp(String id) throws IOException {
        JsonObject json = JsonParser.parseString(new String(read("models/entity/missiles/" + id + ".json"), StandardCharsets.UTF_8)).getAsJsonObject();
        List<PoseDriver> folds = new ArrayList<>();
        GemRenderGltfModel model = model(json, folds);
        Matrix4f[] pose = model.restPalette();
        if (!folds.isEmpty()) {
            GltfPose.evaluate(model.layout(), GltfAnimation.procedural("stow", 1, folds.toArray(PoseDriver[]::new)), 1, pose);
        }
        MissileBuild.Cut cut = MissileBuild.cut(model, pose);
        assertNotNull(cut, "nothing cut");
        ShardCut shards = cut.shards();
        MissilePlan plan = cut.plan();
        int n = shards.shards.length;

        float[] areas = new float[n];
        float wide = 0;
        for (int i = 0; i < n; i++) {
            areas[i] = shards.shards[i].area();
            for (Vector3f p : shards.touch.points[i]) {
                wide = Math.max(wide, 2 * Math.max(Math.abs(p.x - cut.foot().x), Math.abs(p.z - cut.foot().z)));
            }
        }
        Arrays.sort(areas);
        int loose = loose(shards, plan);
        System.out.printf("CUT %s: %.2f wide %.2f high | %d plates, %d rings, %d hinged | m2 %.3f..%.3f..%.3f | %d come loose%n", id, wide, cut.height(), n,
                plan.rings, folds.size(), areas[0], areas[n / 2], areas[n - 1], loose);

        Matrix4f at = new Matrix4f();
        for (int i = 0; i < n; i++) {
            Vector3f centre = shards.shards[i].centre();
            plan.place(i, centre, 0, at);
            assertEquals(0, at.determinant3x3(), "there before it began");
            for (float whole : new float[]{MissilePlan.WHOLE, 1}) {
                assertTrue(plan.place(i, centre, whole + 1e-4F, at).equals(new Matrix4f().translation(centre), 1e-3F), "not in its place at " + whole);
            }
        }
        if (System.getProperty("missile.sheets") != null) {
            sheet(id, cut);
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

    private static void sheet(String id, MissileBuild.Cut cut) throws IOException {
        float scale = 760 / (cut.height() + 1);
        int cell = Math.max(190, (int) (scale * 4)), high = 800;
        BufferedImage out = new BufferedImage(cell * STAGES.length, high, BufferedImage.TYPE_INT_RGB);
        Matrix4f turn = new Matrix4f().rotateX(0.25F).rotateY(0.6F), place = new Matrix4f();
        for (int s = 0; s < STAGES.length; s++) {
            float[][] depth = new float[cell][high];
            for (float[] column : depth) {
                Arrays.fill(column, -Float.MAX_VALUE);
            }
            for (int i = 0; i < cut.shards().shards.length; i++) {
                ShardCut.Shard shard = cut.shards().shards[i];
                cut.plan().place(i, shard.centre(), STAGES[s], place);
                if (place.determinant3x3() == 0) {
                    continue;
                }
                place.translate(-shard.centre().x, -shard.centre().y, -shard.centre().z);
                int colour = Color.HSBtoRGB(i * 0.381966F, 0.55F, cut.plan().there(i, STAGES[s]) ? 0.9F : 1);
                for (Vector3f point : cut.shards().touch.points[i]) {
                    Vector3f p = turn.transformPosition(place.transformPosition(new Vector3f(point)).sub(cut.foot()));
                    int x = (int) (cell / 2F + p.x * scale), y = (int) (high - 40 - p.y * scale), r = (int) Math.max(2, scale * 0.05F);
                    for (int px = Math.max(0, x - r); px <= Math.min(cell - 1, x + r); px++) {
                        for (int py = Math.max(0, y - r); py <= Math.min(high - 1, y + r); py++) {
                            if (p.z > depth[px][py]) {
                                depth[px][py] = p.z;
                                out.setRGB(s * cell + px, py, colour);
                            }
                        }
                    }
                }
            }
        }
        File dir = new File(System.getProperty("missile.sheets"));
        dir.mkdirs();
        ImageIO.write(out, "png", new File(dir, id + ".png"));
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
