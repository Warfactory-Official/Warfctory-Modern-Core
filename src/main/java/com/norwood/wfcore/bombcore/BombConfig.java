package com.norwood.wfcore.bombcore;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class BombConfig {

    public static final ModConfigSpec.IntValue CORES;
    public static final ModConfigSpec.IntValue CORE_DAYS;
    public static final ModConfigSpec.IntValue ASSEMBLY_MINUTES;
    public static final ModConfigSpec.IntValue SMALL_NUKES;
    public static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        CORES = b.comment("Bomb cores on the server at once; 0 = none ever appear.").defineInRange("cores", 3, 0, 64);
        CORE_DAYS = b.comment("Core lifetime, days of server uptime.").defineInRange("coreDays", 14, 1, 365);
        ASSEMBLY_MINUTES = b.comment("Minutes of steady tuning by two players per bomb.").defineInRange("assemblyMinutes", 30, 1, 600);
        SMALL_NUKES = b.comment("Mininuke missiles one faction may hold.").defineInRange("smallNukesPerFaction", 4, 0, 1024);
        SPEC = b.build();
    }

    private BombConfig() {}

    public static long coreTicks() {
        return CORE_DAYS.get() * 1_728_000L;
    }

    public static int assemblyTicks() {
        return ASSEMBLY_MINUTES.get() * 1200;
    }
}
