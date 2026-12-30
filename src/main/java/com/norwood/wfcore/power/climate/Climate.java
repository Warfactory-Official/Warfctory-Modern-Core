package com.norwood.wfcore.power.climate;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Air temperature of a site, one source for the pack; tunable from KubeJS through {@code WFCompute.config()}.
 * Machines read it on load or when their structure forms and keep the value.
 */
public final class Climate {

    private Climate() {}

    private static volatile double ambientNether = 70.0;
    private static volatile double ambientEnd = 5.0;
    private static volatile double ambientBiomeScale = 30.0;
    private static volatile double ambientBiomeOffset = -5.0;

    public static double ambientNether() {
        return ambientNether;
    }

    public static double ambientEnd() {
        return ambientEnd;
    }

    public static double ambientBiomeScale() {
        return ambientBiomeScale;
    }

    public static double ambientBiomeOffset() {
        return ambientBiomeOffset;
    }

    public static void ambientNether(double v) {
        ambientNether = v;
    }

    public static void ambientEnd(double v) {
        ambientEnd = v;
    }

    public static void ambientBiomeScale(double v) {
        ambientBiomeScale = v;
    }

    public static void ambientBiomeOffset(double v) {
        ambientBiomeOffset = v;
    }

    /** 0 dry to 1 wet; the air of the Nether and the End is dry. */
    public static double humidity(Level level, BlockPos pos) {
        if (level.dimension() == Level.NETHER || level.dimension() == Level.END) return 0;
        return level.getBiome(pos).value().getModifiedClimateSettings().downfall();
    }

    /** °C around a machine. */
    public static double ambient(Level level, BlockPos pos) {
        if (level.dimension() == Level.NETHER) return ambientNether;
        if (level.dimension() == Level.END) return ambientEnd;
        return level.getBiome(pos).value().getBaseTemperature() * ambientBiomeScale + ambientBiomeOffset;
    }
}
