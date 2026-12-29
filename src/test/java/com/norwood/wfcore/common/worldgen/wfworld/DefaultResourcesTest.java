package com.norwood.wfcore.common.worldgen.wfworld;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wf.wflib.world.api.ResourceGenerator;
import com.wf.wflib.world.gen.ResourcesGen;
import com.wf.wflib.world.gen.WfConfig;
import com.wf.wflib.world.live.DefaultResources;

import com.norwood.wfcore.integration.wflib.world.EconGenerator;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultResourcesTest {

    private static final Path WORKSPACE = Path.of(System.getProperty("wfworld.workspace", "../worldgen-workspace"));

    @BeforeAll
    static void systems() {
        WorldTestSystems.install();
    }

    private static JsonObject catalog() throws IOException {
        Path file = WORKSPACE.resolve("resource_catalog.wf2.json");
        Assumptions.assumeTrue(Files.isRegularFile(file), "no catalog at " + file.toAbsolutePath());
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private static Map<String, Set<String>> ids(JsonObject catalog) {
        Map<String, Set<String>> out = new HashMap<>();
        catalog.entrySet().forEach(e -> {
            Set<String> set = new HashSet<>();
            e.getValue().getAsJsonArray().forEach(x -> set.add(x.getAsJsonObject().get("id").getAsString()));
            out.put(e.getKey(), set);
        });
        return out;
    }

    private static List<JsonObject> rules(JsonObject catalog) {
        long started = System.nanoTime();
        JsonObject resources = DefaultResources.of(List.<ResourceGenerator>of(new EconGenerator()), catalog,
                ids(catalog));
        System.out.println("default resources: " + (System.nanoTime() - started) / 1_000_000L + " ms");
        assertNotNull(resources);
        WfConfig c = WfConfig.defaults();
        DefaultResources.apply(c, resources);
        assertEquals(List.of(), ResourcesGen.validate(c, ids(catalog)));
        assertEquals(c.resources.rules().size(), WfConfig.parse(c.json()).resources.rules().size());
        return c.resources.rules();
    }

    private static List<String> names(List<JsonObject> rules) {
        return rules.stream().map(r -> r.get("name").getAsString()).toList();
    }

    @Test
    void seasonCatalog() throws IOException {
        List<JsonObject> rules = rules(catalog());
        List<JsonObject> counted = rules.stream().filter(r -> r.has("count")).toList();
        assertEquals(22, counted.size());
        assertEquals(80, counted.stream().mapToInt(r -> r.get("count").getAsInt()).sum());
        assertTrue(names(rules).containsAll(List.of("claim vein clumps", "stock claim veins off", "rich uranium",
                "lithium")));
    }

    @Test
    void catalogWithoutPackContent() throws IOException {
        JsonObject catalog = catalog();
        catalog.entrySet().forEach(e -> {
            JsonArray kept = new JsonArray();
            for (JsonElement x : e.getValue().getAsJsonArray()) {
                String id = x.getAsJsonObject().get("id").getAsString();
                if (!id.startsWith("wf2") && !id.startsWith("warforge")) {
                    kept.add(x);
                }
            }
            e.setValue(kept);
        });
        List<String> names = names(rules(catalog));
        for (String gone : List.of("claim vein clumps", "stock claim veins off", "rich uranium", "lithium")) {
            assertFalse(names.contains(gone), gone);
        }
        assertTrue(names.contains("stock deposits off"));
    }
}
