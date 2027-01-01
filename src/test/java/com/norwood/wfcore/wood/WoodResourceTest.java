package com.norwood.wfcore.wood;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WoodResourceTest {

    private static final Path MAIN = Path.of("src/main/resources");
    private static final Path GENERATED = Path.of("src/generated/resources");
    private static final List<String> ROOTED = List.of("panama_rubber", "rubber_fig");
    private static final List<String> SPECIES = List.of("rubber", "panama_rubber", "rubber_fig");

    private static List<String> primitives() {
        List<String> blocks = new ArrayList<>(List.of("light_brittle_charcoal", "dense_brittle_charcoal"));
        for (String w : ROOTED) {
            blocks.addAll(List.of(w + "_log", "stripped_" + w + "_log", w + "_planks", w + "_leaves", w + "_sapling"));
        }
        return blocks;
    }

    private static List<String> dynamics() {
        List<String> blocks = new ArrayList<>();
        for (String w : SPECIES) {
            blocks.addAll(List.of(w + "_branch", "stripped_" + w + "_branch", "dynamic_" + w + "_leaves",
                    "dynamic_" + w + "_sapling"));
        }
        ROOTED.forEach(w -> blocks.add(w + "_root"));
        return blocks;
    }

    private static JsonElement json(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path));
    }

    @Test
    void everyJsonParses() throws IOException {
        for (Path root : List.of(MAIN, GENERATED)) {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                    try {
                        json(file);
                    } catch (RuntimeException e) {
                        throw new AssertionError(file.toString(), e);
                    }
                }
            }
        }
    }

    @Test
    void everyBlockHasStateModelAndLang() throws IOException {
        JsonObject lang = json(MAIN.resolve("assets/wfcore/lang/en_us.json")).getAsJsonObject();
        List<String> blocks = primitives();
        blocks.addAll(dynamics());
        for (String block : blocks) {
            Path state = MAIN.resolve("assets/wfcore/blockstates/" + block + ".json");
            assertTrue(Files.exists(state), state.toString());
            for (var variant : json(state).getAsJsonObject().getAsJsonObject("variants").entrySet()) {
                String model = variant.getValue().getAsJsonObject().get("model").getAsString();
                if (model.startsWith("wfcore:")) {
                    Path file = MAIN.resolve("assets/wfcore/models/" + model.substring("wfcore:".length()) + ".json");
                    assertTrue(Files.exists(file), file.toString());
                }
            }
            assertTrue(lang.has("block.wfcore." + block), "lang " + block);
        }
    }

    @Test
    void everyBlockHasLoot() {
        for (String block : primitives()) {
            Path loot = GENERATED.resolve("data/wfcore/loot_table/blocks/" + block + ".json");
            assertTrue(Files.exists(loot), loot.toString());
        }
        for (String w : SPECIES) {
            for (String loot : List.of("trees/branches/" + w, "trees/branches/stripped_" + w, "trees/leaves/" + w,
                    "trees/voluntary/" + w, "blocks/dynamic_" + w + "_leaves")) {
                Path file = MAIN.resolve("data/wfcore/loot_table/" + loot + ".json");
                assertTrue(Files.exists(file), file.toString());
            }
        }
    }

    /** DT joins adjacent branch blocks: a code whose cells touch off its own edges is a looped network. */
    @Test
    void joCodesAreTrees() throws IOException {
        String digits = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        int[][] step = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
        for (String species : SPECIES) {
            Set<Integer> radii = new HashSet<>();
            for (String line : Files.readAllLines(MAIN.resolve("trees/wfcore/jo_codes/" + species + ".txt"))) {
                String[] parts = line.split(":");
                radii.add(Integer.parseInt(parts[0]));
                Set<List<Integer>> cells = new HashSet<>();
                List<int[]> forks = new ArrayList<>();
                int[] at = {0, 0, 0};
                cells.add(List.of(0, 0, 0));
                int edges = 0;
                for (char c : parts[1].toCharArray()) {
                    int bits = digits.indexOf(c);
                    for (int code : new int[]{bits >> 3, bits & 7}) {
                        if (code == 6) {
                            forks.add(at.clone());
                        } else if (code == 7) {
                            if (!forks.isEmpty()) at = forks.removeLast();
                        } else {
                            at = new int[]{at[0] + step[code][0], at[1] + step[code][1], at[2] + step[code][2]};
                            assertTrue(cells.add(List.of(at[0], at[1], at[2])), species + " overlaps: " + line);
                            edges++;
                        }
                    }
                }
                int touching = 0;
                for (List<Integer> cell : cells) {
                    for (int dir : new int[]{1, 3, 5}) {
                        if (cells.contains(List.of(cell.get(0) + step[dir][0], cell.get(1) + step[dir][1],
                                cell.get(2) + step[dir][2]))) touching++;
                    }
                }
                assertEquals(edges, touching, species + " loops: " + line);
            }
            assertEquals(Set.of(2, 3, 4, 5, 6, 7, 8), radii, species);
        }
    }

    @Test
    void tierFromTags() {
        assertEquals(WoodTier.LIGHT, WoodTier.of(WoodTier.LIGHT_BLOCKS::equals));
        assertEquals(WoodTier.DENSE, WoodTier.of(WoodTier.DENSE_BLOCKS::equals));
        assertEquals(WoodTier.MEDIUM, WoodTier.of(tag -> false));
        assertEquals(List.of(14, 17, 20), Stream.of(WoodTier.values()).map(t -> t.charcoal).toList());
    }
}
