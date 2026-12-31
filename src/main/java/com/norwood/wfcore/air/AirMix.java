package com.norwood.wfcore.air;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;

import com.gregtechceu.gtceu.GTCEu;
import com.norwood.wfcore.WFCore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What the air of a place holds: one table per dimension, and what swamps, caves and height add to the overworld's. */
final class AirMix {

    static final ResourceLocation SWAMP = WFCore.id("swamp"), CAVE = WFCore.id("cave"), HEIGHT = WFCore.id("height");
    static final int CUTS = 4;

    /** @param share of the air; @param cut lowest setting of the dial that yields it */
    record Gas(ResourceLocation id, double share, int cut) {

        Fluid fluid() {
            return BuiltInRegistries.FLUID.getOptional(id).orElseThrow(() -> new IllegalStateException("No fluid " + id));
        }
    }

    private static final Map<ResourceLocation, List<Gas>> PLACES = new LinkedHashMap<>();

    static {
        ResourceLocation ground = Level.OVERWORLD.location(), nether = Level.NETHER.location(), end = Level.END.location();
        put(ground, "nitrogen", 0.7, 1);
        put(ground, "oxygen", 0.22, 1);
        put(ground, "carbon_dioxide", 0.05, 2);
        put(ground, "argon", 0.01, 2);
        put(ground, "helium", 0.02, 3);
        put(ground, "neon", 0.004, 3);
        put(ground, "krypton", 0.004, 4);
        put(ground, "xenon", 0.002, 4);
        put(SWAMP, "methane", 0.04, 2);
        put(CAVE, "carbon_dioxide", 0.05, 2);
        put(CAVE, "radon", 0.002, 4);
        put(HEIGHT, "helium", 0.01, 3);
        put(HEIGHT, "neon", 0.003, 3);
        put(nether, "carbon_monoxide", 0.72, 1);
        put(nether, "coal_gas", 0.1, 1);
        put(nether, "hydrogen_sulfide", 0.075, 2);
        put(nether, "sulfur_dioxide", 0.075, 2);
        put(nether, "helium_3", 0.025, 3);
        put(nether, "neon", 0.005, 4);
        put(end, "nitrogen_dioxide", 0.61, 1);
        put(end, "deuterium", 0.25, 1);
        put(end, "helium", 0.075, 2);
        put(end, "tritium", 0.05, 3);
        put(end, "krypton", 0.005, 4);
        put(end, "xenon", 0.005, 4);
        put(end, "radon", 0.005, 4);
    }

    private AirMix() {}

    private static void put(ResourceLocation place, String gas, double share, int cut) {
        put(place, new Gas(GTCEu.id(gas), share, cut));
    }

    static void put(ResourceLocation place, Gas gas) {
        List<Gas> table = PLACES.computeIfAbsent(place, key -> new ArrayList<>());
        table.removeIf(old -> old.id.equals(gas.id));
        table.add(gas);
    }

    static void clear(ResourceLocation place) {
        PLACES.put(place, new ArrayList<>());
    }

    /** Of a dimension, by default the overworld's. */
    static List<Gas> of(ResourceLocation dimension) {
        return PLACES.getOrDefault(dimension, PLACES.get(Level.OVERWORLD.location()));
    }

    /** {@code base} with {@code times} as much of {@code extra} on top. */
    static List<Gas> with(List<Gas> base, ResourceLocation extra, double times) {
        List<Gas> sum = new ArrayList<>(base);
        for (Gas more : PLACES.getOrDefault(extra, List.of())) {
            int at = 0;
            while (at < sum.size() && !sum.get(at).id.equals(more.id)) at++;
            if (at == sum.size()) sum.add(new Gas(more.id, more.share * times, more.cut));
            else sum.set(at, new Gas(more.id, sum.get(at).share + more.share * times, Math.min(sum.get(at).cut, more.cut)));
        }
        return sum;
    }
}
