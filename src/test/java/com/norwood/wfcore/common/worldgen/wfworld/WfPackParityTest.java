package com.norwood.wfcore.common.worldgen.wfworld;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import com.wf.wflib.world.gen.Overrides;
import com.wf.wflib.world.gen.ResourcesGen;
import com.wf.wflib.world.gen.RoadRouter;
import com.wf.wflib.world.gen.Validate;
import com.wf.wflib.world.gen.WfConfig;
import com.wf.wflib.world.gen.WfPack;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Java port vs Go wfworld, per fixture case: every pack file (JSON by value, README by text), problems, roads.
 * Fixtures: {@code WFWORLD_JAVAPORT=1 go test ./internal/build -run JavaPort} in worldgen-workspace.
 */
class WfPackParityTest {

    @BeforeAll
    static void systems() {
        WorldTestSystems.install();
    }


    private static final Path WORKSPACE = Path.of(System.getProperty("wfworld.workspace",
            "../worldgen-workspace"));
    private static final Path FIXTURES = WORKSPACE.resolve("internal/build/testdata/javaport");
    private static final Path REFDATA = WORKSPACE.resolve("internal/refdata");

    static final Overrides.RefData REF = new Overrides.RefData() {
        @Override
        public JsonElement read(String layer, String path) {
            try {
                return JsonParser.parseString(Files.readString(REFDATA.resolve(layer).resolve(path)));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @Override
        public List<String> list(String layer, String dir) {
            try (Stream<Path> s = Files.list(REFDATA.resolve(layer).resolve(dir))) {
                return s.map(p -> p.getFileName().toString()).sorted().toList();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    };

    static int firstOctave(String id) {
        int colon = id.indexOf(':');
        String path = "data/" + id.substring(0, colon) + "/worldgen/noise/" + id.substring(colon + 1) + ".json";
        for (String layer : List.of("lithosphere", "vanilla")) {
            Path p = REFDATA.resolve(layer).resolve(path);
            if (Files.isRegularFile(p)) {
                return REF.read(layer, path).getAsJsonObject().get("firstOctave").getAsInt();
            }
        }
        return -9;
    }

    @TestFactory
    Stream<DynamicTest> matchesGo() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(FIXTURES), "no Go fixtures at " + FIXTURES.toAbsolutePath());
        List<Path> cases;
        try (Stream<Path> s = Files.list(FIXTURES)) {
            cases = s.sorted().toList();
        }
        return cases.stream().map(dir -> DynamicTest.dynamicTest(dir.getFileName().toString(), () -> check(dir)));
    }

    private static void check(Path dir) throws IOException {
        WfConfig c = WfConfig.parse(Files.readString(dir.resolve("config.json")));
        List<String> problems = new ArrayList<>(Validate.config(c));
        problems.addAll(ResourcesGen.validate(c, null));
        List<String> want = new ArrayList<>();
        JsonParser.parseString(Files.readString(dir.resolve("problems.json"))).getAsJsonArray()
                .forEach(e -> want.add(e.getAsString()));
        assertEquals(String.join("\n", want), String.join("\n", problems), "problems");

        WfPack p = WfPack.build(c, null, WfPackParityTest::firstOctave, REF);
        Path bin = dir.resolve("roads_input.bin");
        if (Files.isRegularFile(bin)) {
            ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(bin)).order(ByteOrder.LITTLE_ENDIAN);
            int n = b.getInt();
            double[] axis = new double[n];
            for (int i = 0; i < n; i++) {
                axis[i] = b.getDouble();
            }
            double[] height = new double[n * n];
            for (int i = 0; i < n * n; i++) {
                height[i] = b.getDouble();
            }
            boolean[] land = new boolean[n * n];
            for (int i = 0; i < n * n; i++) {
                land[i] = b.get() != 0;
            }
            p.assemble(RoadRouter.build(c, axis, height, land));
            p.files.remove(WfPack.CONFIG_FILE);
        }
        Path packDir = dir.resolve("pack");
        TreeSet<String> goFiles = new TreeSet<>();
        try (Stream<Path> s = Files.walk(packDir)) {
            s.filter(Files::isRegularFile).forEach(f -> goFiles.add(packDir.relativize(f).toString()
                    .replace('\\', '/')));
        }
        assertEquals(goFiles, new TreeSet<>(p.files.keySet()), "file set");
        List<String> bad = new ArrayList<>();
        for (String path : goFiles) {
            String goText = Files.readString(packDir.resolve(path));
            String javaText = new String(p.files.get(path), StandardCharsets.UTF_8);
            if (!path.endsWith(".json") && !path.endsWith(".mcmeta")) {
                if (!goText.equals(javaText)) {
                    bad.add(path + ": text differs\n--- go\n" + goText + "\n--- java\n" + javaText);
                }
                continue;
            }
            String diff = diff("", JsonParser.parseString(goText), JsonParser.parseString(javaText));
            if (diff != null) {
                bad.add(path + ": " + diff);
            }
        }
        if (!bad.isEmpty()) {
            fail(bad.size() + " file(s) differ:\n" + String.join("\n", bad.subList(0, Math.min(5, bad.size()))));
        }
    }

    /** First difference, numbers compared as doubles (Go prints 40000 where Gson prints 40000.0). */
    static String diff(String at, JsonElement a, JsonElement b) {
        if (a.isJsonNull() || b.isJsonNull()) {
            return a.isJsonNull() && b.isJsonNull() ? null : at + ": " + a + " != " + b;
        }
        if (a instanceof JsonPrimitive pa && b instanceof JsonPrimitive pb) {
            if (pa.isNumber() && pb.isNumber()) {
                double x = pa.getAsDouble(), y = pb.getAsDouble();
                return Double.doubleToLongBits(x) == Double.doubleToLongBits(y) ? null : at + ": " + x + " != " + y +
                        " (ulps " + Math.abs(Double.doubleToLongBits(x) - Double.doubleToLongBits(y)) + ")";
            }
            return pa.equals(pb) ? null : at + ": " + pa + " != " + pb;
        }
        if (a instanceof JsonArray xa && b instanceof JsonArray xb) {
            if (xa.size() != xb.size()) {
                return at + ": length " + xa.size() + " != " + xb.size();
            }
            for (int i = 0; i < xa.size(); i++) {
                String d = diff(at + "[" + i + "]", xa.get(i), xb.get(i));
                if (d != null) {
                    return d;
                }
            }
            return null;
        }
        if (a instanceof JsonObject oa && b instanceof JsonObject ob) {
            Map<String, JsonElement> ma = new TreeMap<>(oa.asMap()), mb = new TreeMap<>(ob.asMap());
            if (!ma.keySet().equals(mb.keySet())) {
                return at + ": keys " + ma.keySet() + " != " + mb.keySet();
            }
            for (String k : ma.keySet()) {
                String d = diff(at + "." + k, ma.get(k), mb.get(k));
                if (d != null) {
                    return d;
                }
            }
            return null;
        }
        return at + ": kind " + a + " != " + b;
    }
}
