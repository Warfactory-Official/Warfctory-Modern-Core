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
