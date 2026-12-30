package com.norwood.wfcore.power.solaris;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

/** Where the sun stands and what a tower makes of it. */
public final class Sun {

    private static final double OVER_AT_MOST_LOSS = 0.5;

    private Sun() {}

    /** Towards the sun; {@code angle} as {@link Level#getSunAngle}. */
    public static Vec3 direction(float angle) {
        return new Vec3(-Mth.sin(angle), Mth.cos(angle), 0);
    }

    /** 0 below the horizon, 1 from 30 degrees up. */
    static double height(float angle) {
        return Mth.clamp(2 * Mth.cos(angle), 0, 1);
    }

    /** 0 at night and under rain, 1 for most of a clear day. Either side. */
    public static double strength(Level level, BlockPos at) {
        if (!level.dimensionType().hasSkyLight()) return 0;
        boolean dry = level.getBiome(at).value().getPrecipitationAt(at) == Biome.Precipitation.NONE;
        return height(level.getSunAngle(1)) * (dry ? 1 : 1 - level.getRainLevel(1));
    }

    /** Recipes at once with light of {@code suns} mirrors, before rounding. */
    static double runs(double suns, double perRun, double most) {
        return Math.min(most, 1 + suns / perRun);
    }

    /** Mirrors at full sun the coils take. */
    static double limit(int layers, int kelvin, double kelvinPerMirror) {
        return layers * kelvin / kelvinPerMirror;
    }

    /** Share of the metal that burns: {@code most} at half as much light again as the coils take. */
    static double loss(double suns, double limit, double most) {
        return Mth.clamp((suns / limit - 1) / OVER_AT_MOST_LOSS, 0, 1) * most;
    }
}
