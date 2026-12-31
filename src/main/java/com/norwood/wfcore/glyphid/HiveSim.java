package com.norwood.wfcore.glyphid;

import net.minecraft.util.Mth;

/** Temper of a captive queen and warmth of an incubator. Shares, 1 = full. */
final class HiveSim {

    private static final double CALMEST = 0.1, PER_PACE = 0.22, HUNGER = 0.9, PER_FAULT = 0.13;

    private HiveSim() {}

    /** Strain she settles at; from 1 on she breaks out. */
    static double temper(int pace, double hunger, int faults, double sedation) {
        return (CALMEST + PER_PACE * (pace - 1) + HUNGER * hunger + PER_FAULT * faults) * (1 - sedation);
    }

    static double towards(double now, double goal, double step) {
        return now < goal ? Math.min(goal, now + step) : Math.max(goal, now - step);
    }

    /** Speed of hatching: few eggs keep each other cold, many choke. Best with half the pods full. */
    static double hatching(int full, int pods, double alone, double packed) {
        double twice = 2.0 * full / pods;
        return twice <= 1 ? Mth.lerp(twice, alone, 1) : Mth.lerp(twice - 1, 1, packed);
    }
}
