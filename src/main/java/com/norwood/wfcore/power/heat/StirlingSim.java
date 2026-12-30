package com.norwood.wfcore.power.heat;

import net.minecraft.util.Mth;

/** Arithmetic of a Stirling engine, temperatures in degrees Celsius. */
public final class StirlingSim {

    private static final double KELVIN = 273.15;

    private StirlingSim() {}

    /** Share of the heat that becomes power; {@code quality} of what physics allows between the two temperatures. */
    public static double efficiency(double hot, double cold, double quality) {
        return hot <= cold ? 0 : quality * (1 - (cold + KELVIN) / (hot + KELVIN));
    }

    /** Speed it settles at, 0 to 1: none up to {@code stall} degrees of difference, all from {@code full}. */
    public static double speed(double difference, double stall, double full) {
        return Mth.clamp((difference - stall) / (full - stall), 0, 1);
    }

    /** Where the hot end settles when it gets {@code got} of the {@code wanted} heat. */
    public static double hotEnd(double fire, double cold, double got, double wanted) {
        return wanted <= 0 ? cold : cold + (fire - cold) * Math.min(1, got / wanted);
    }

    /** Heat the metal holds at {@code bar}. */
    public static double limit(double metal, double bar, double perBar) {
        return metal - perBar * Math.max(0, bar - 1);
    }
}
