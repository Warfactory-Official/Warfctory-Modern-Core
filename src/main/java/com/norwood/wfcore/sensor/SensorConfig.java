package com.norwood.wfcore.sensor;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class SensorConfig {

    /** Ground heights are kept this far out; hills hide nothing beyond. */
    private static final double FIELD = 2000;

    /**
     * @param sight blocks at which a target of strength 1 is found
     * @param link  blocks to the hub or the next relay
     */
    public record Station(ModConfigSpec.DoubleValue sight, ModConfigSpec.DoubleValue link) {}

    public static final Station RADAR, THERMAL, SEISMIC, SONAR;
    public static final ModConfigSpec.IntValue RELAY_RANGE, RELAY_LONGEST, RELAY_DRAW, HUB_DRAW, KEEP_MOST, KEEP_GRACE, KEEP_FEEDER;
    public static final ModConfigSpec.BooleanValue KEEP_LOADED;
    public static final ModConfigSpec.DoubleValue RELAY_GROWTH;
    public static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Ranges in blocks. Changes apply without a restart.",
                "Entities are only found in loaded chunks.");
        RADAR = station(b, "radar", 1500, FIELD, 128, "Range for a target of size 1. 16 times the size = twice the range.");
        THERMAL = station(b, "thermal", 340, FIELD, 112, "Range for heat 1 (a running engine). Missiles: 1.5 times this, people: 0.2 times.");
        SEISMIC = station(b, "seismic", 2000, 100_000, 96,
                "Sensitivity. Only blasts strong enough for their distance are heard, never beyond 4096.",
                "At 2000 through soil: TNT (4) 440, missile (15) 1040, 35 1530, 100 2190.",
                "Rock carries about twice as far, sand half. Digging and vehicles get louder with it too.");
        SONAR = station(b, "sonar", 384, FIELD, 96, "Range for noise 1. 4 times the noise = twice the range.");
        b.comment("A link is as long as its shorter end allows.").push("relay_mast");
        RELAY_RANGE = b.comment("Shortest and cheapest reach").defineInRange("range", 1500, 1, 100_000);
        RELAY_LONGEST = b.comment("Longest reach a player can set").defineInRange("longestRange", 2500, 1, 100_000);
        RELAY_DRAW = b.comment("EU/t at the shortest reach").defineInRange("draw", 8, 0, 1_000_000);
        RELAY_GROWTH = b.comment("EU/t grows with reach to this power. 2.7: 18 EU/t at 2000 blocks, 32 at 2500")
                .defineInRange("drawGrowth", 2.7, 0, 10);
        b.pop().comment("Its reach: hubRange in wflib/recon.toml").push("network_hub");
        HUB_DRAW = b.comment("EU/t").defineInRange("draw", 30, 0, 1_000_000);
        b.pop().comment("Stations, masts and hubs with power and a route to a hub keep their chunks loaded.").push("keep_loaded");
        KEEP_LOADED = b.comment("false = they stop when nobody is near").define("enabled", true);
        KEEP_MOST = b.comment("Most of them per network, oldest first").defineInRange("perNetwork", 16, 0, 100_000);
        KEEP_GRACE = b.comment("Seconds without power or route before the chunks are let go").defineInRange("grace", 600, 0, 1_000_000);
        KEEP_FEEDER = b.comment("The sending end of a power line that feeds one stays loaded too, this many chunks around its first pylon")
                .defineInRange("feederRadius", 1, 0, 4);
        b.pop();
        SPEC = b.build();
    }

    private SensorConfig() {}

    private static Station station(ModConfigSpec.Builder b, String name, double sight, double most, double link, String... comment) {
        b.push(name);
        Station station = new Station(b.comment(comment).defineInRange("range", sight, 1, most),
                b.comment("Reach of the radio link").defineInRange("link", link, 1, 100_000));
        b.pop();
        return station;
    }
}
