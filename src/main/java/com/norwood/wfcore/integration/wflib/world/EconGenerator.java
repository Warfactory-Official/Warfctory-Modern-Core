package com.norwood.wfcore.integration.wflib.world;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wf.wflib.world.api.ResourceGenerator;

import com.norwood.wfcore.common.worldgen.wfworld.Econ;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** gt-economy {@link Econ} as the editor's ore-distribution generator; snapshot loaded on first use. */
public final class EconGenerator implements ResourceGenerator {

    private Econ econ;

    private synchronized Econ econ() {
        if (econ == null) {
            try (InputStream in = EconGenerator.class.getResourceAsStream("/assets/wfcore/wfworld/econ.json")) {
                econ = new Econ(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                        .getAsJsonObject());
            } catch (IOException e) {
                throw new UncheckedIOException("econ snapshot", e);
            }
        }
        return econ;
    }

    @Override
    public String name() {
        return "Generate ore distribution";
    }

    @Override
    public String hint() {
        return "Economy-driven zones + rules (gt-economy). Tweak the dials, generate seeded attempts, click one to " +
                "load it into Resource layers + Zones, then hand-edit.";
    }

    @Override
    public JsonObject defaultParams() {
        return econ().defaultParams.deepCopy();
    }

    @Override
    public Result generate(JsonObject params, JsonObject catalog, List<String> seeds) {
        Econ.Result r = econ().generate(params, catalog, seeds);
        return new Result(r.attempts().stream().map(a -> new Attempt(a.resources())).toList(), r.report());
    }

    /** Empty suffix => zone seed strings of the season config. */
    @Override
    public JsonObject defaultResources(JsonObject catalog) {
        return econ().generate(defaultParams(), catalog, List.of("")).attempts().getFirst().resources();
    }

    @Override
    public List<String> thumbnailZones() {
        return List.of("hot_high", "hot_low", "claim_district", "inland");
    }

    @Override
    public String legend() {
        return "R = ore hotspot · G = scatter-forcing hotspot · B = claim ore district";
    }
}
