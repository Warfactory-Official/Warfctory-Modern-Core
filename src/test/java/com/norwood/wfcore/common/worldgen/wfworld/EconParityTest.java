package com.norwood.wfcore.common.worldgen.wfworld;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Java Econ vs Go econ.Generate (fixture: WFWORLD_JAVAPORT=1 go test ./internal/econ -run JavaPort). */
class EconParityTest {

    private static final Path WORKSPACE = Path.of(System.getProperty("wfworld.workspace", "../worldgen-workspace"));

    @Test
    void matchesGo() throws IOException {
        Path fixture = WORKSPACE.resolve("internal/econ/testdata/generate.json");
        Assumptions.assumeTrue(Files.isRegularFile(fixture), "no Go fixture at " + fixture.toAbsolutePath());
        Econ econ = new Econ(JsonParser.parseString(Files.readString(Path.of(
                "src/main/resources/assets/wfcore/wfworld/econ.json"))).getAsJsonObject());
        JsonObject catalog = JsonParser.parseString(Files.readString(WORKSPACE.resolve("resource_catalog.wf2.json")))
                .getAsJsonObject();
        Econ.Result r = econ.generate(econ.defaultParams, catalog, List.of("_a_0", "_a_1"));
        JsonObject go = JsonParser.parseString(Files.readString(fixture)).getAsJsonObject();
        // Go sort.Slice is unstable: equal shares print in arbitrary order => compare as sorted lines.
        List<String> want = new java.util.ArrayList<>(List.of(go.get("report").getAsString().split("\n", -1)));
        List<String> got = new java.util.ArrayList<>(List.of(r.report().split("\n", -1)));
        want.sort(null);
        got.sort(null);
        assertEquals(want, got);
        JsonArray attempts = go.getAsJsonArray("attempts");
        assertEquals(attempts.size(), r.attempts().size());
        for (int i = 0; i < attempts.size(); i++) {
            JsonObject a = attempts.get(i).getAsJsonObject();
            assertEquals(a.get("seed").getAsString(), r.attempts().get(i).seed());
            assertNull(diff("attempt " + i, a.get("resources"), r.attempts().get(i).resources()));
        }
    }

    /** Numbers within 1e-12 relative: Go sums over random map order. */
    static String diff(String at, JsonElement a, JsonElement b) {
        if (a instanceof JsonPrimitive pa && b instanceof JsonPrimitive pb && pa.isNumber() && pb.isNumber()) {
            double x = pa.getAsDouble(), y = pb.getAsDouble();
            return Math.abs(x - y) <= 1e-12 * Math.max(1, Math.abs(x)) ? null : at + ": " + x + " != " + y;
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
            var ma = new TreeMap<>(oa.asMap());
            var mb = new TreeMap<>(ob.asMap());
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
        return a.equals(b) ? null : at + ": " + a + " != " + b;
    }
}
