package com.norwood.wfcore.power.climate;

/** What the site temperature does to machines; temperatures in °C unless named otherwise. */
public final class ClimateMath {

    private ClimateMath() {}

    /** Output factor of a gas turbine: up below {@code reference}, down above it, at most {@code max} either way. */
    public static double turbineOutput(double ambient, double reference, double perDegree, double max) {
        return 1 + Math.clamp((reference - ambient) * perDegree, -max, max);
    }

    /** Output factor of a combustion engine. */
    public static double engineOutput(double ambient, double coldBelow, double coldLoss) {
        return ambient < coldBelow ? 1 - coldLoss : 1;
    }

    /** Degrees above {@code hotAbove}, negative below {@code coldBelow}, 0 between. */
    public static double beyond(double ambient, double coldBelow, double hotAbove) {
        return Math.max(0, ambient - hotAbove) - Math.max(0, coldBelow - ambient);
    }

    /** Ticks a cold engine cranks before it fires. */
    public static int coldStartTicks(double ambient, double coldBelow, double ticksPerDegree) {
        return ambient < coldBelow ? (int) Math.ceil((coldBelow - ambient) * ticksPerDegree) : 0;
    }

    /** Air temperature around a transformer in kelvin; {@code base} at the {@code reference} site. */
    public static double transformerAir(double ambient, double reference, double base, double perDegree) {
        return base + (ambient - reference) * perDegree;
    }
}
