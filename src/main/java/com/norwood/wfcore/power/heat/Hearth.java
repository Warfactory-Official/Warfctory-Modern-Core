package com.norwood.wfcore.power.heat;

import org.jetbrains.annotations.Nullable;

import static com.norwood.wfcore.power.heat.HeatContent.WARMING;

/** The fire side of one stack or pot: the bed below it and how hot it got. */
final class Hearth {

    private static final double AIR = 20;

    @Nullable
    HeaterMachine bed;
    /** Without the fire's flicker. */
    private double warmth = AIR;
    private double celsius = AIR, taken;

    void tick(long time) {
        boolean lit = bed != null && bed.isLit();
        double aim = lit ? bed.temperature() : AIR;
        warmth += (aim - warmth) / WARMING.get();
        celsius = warmth + (lit ? bed.flicker(time) * Math.min(1, (warmth - AIR) / (aim - AIR)) : 0);
    }

    double celsius() {
        return celsius;
    }

    int saved() {
        return (int) Math.round(warmth);
    }

    void warm(double celsius) {
        warmth = this.celsius = celsius;
    }

    /** Draws heat for up to {@code top} steps; returns the steps it pays for. */
    double work(HeatRange range, double perStep, double top) {
        double wanted = top * range.speed(celsius);
        if (bed == null || !bed.isFormed()) return 0;
        double steps = bed.drawForHearth(perStep * wanted) / perStep;
        taken += steps;
        return steps;
    }

    /** Steps since the last call. */
    double takeCount() {
        double count = taken;
        taken = 0;
        return count;
    }
}
