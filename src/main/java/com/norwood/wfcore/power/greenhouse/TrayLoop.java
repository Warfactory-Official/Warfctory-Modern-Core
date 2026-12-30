package com.norwood.wfcore.power.greenhouse;

import net.minecraft.util.Mth;

/** Way of the chain over its two wheels, in blocks from the tower's middle on the ground. */
public final class TrayLoop {

    public static final float LOW = 4.55F, HIGH = 8.75F, RADIUS = 1.9F, RISE = HIGH - LOW, LENGTH = 2 * RISE + Mth.TWO_PI * RADIUS;

    /** @param angle of a chain link lying along the way */
    public record Spot(float x, float y, float angle) {}

    private TrayLoop() {}

    public static Spot at(double round) {
        float t = (float) ((round - Math.floor(round)) * LENGTH), bend = Mth.PI * RADIUS;
        if (t < RISE) return new Spot(RADIUS, LOW + t, Mth.HALF_PI);
        t -= RISE;
        if (t < bend) return new Spot(RADIUS * Mth.cos(t / RADIUS), HIGH + RADIUS * Mth.sin(t / RADIUS), t / RADIUS + Mth.HALF_PI);
        t -= bend;
        if (t < RISE) return new Spot(-RADIUS, HIGH - t, Mth.HALF_PI);
        t -= RISE;
        return new Spot(-RADIUS * Mth.cos(t / RADIUS), LOW - RADIUS * Mth.sin(t / RADIUS), t / RADIUS - Mth.HALF_PI);
    }
}
