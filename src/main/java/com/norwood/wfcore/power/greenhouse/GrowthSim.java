package com.norwood.wfcore.power.greenhouse;

import net.minecraft.util.Mth;

/** What light, warmth, air and soil make of a crop's growth. Shares, 1 = as listed. */
final class GrowthSim {

    private static final double FULL_WARMTH_OVER = 10;

    private GrowthSim() {}

    /** Warmth without heating: none at {@code least} degrees, all from ten above it; falls again over {@code most}. */
    static double warmth(double celsius, double least, double most) {
        return celsius > most ? Math.max(0, 1 - (celsius - most) / (2 * FULL_WARMTH_OVER)) : Mth.clamp((celsius - least) / FULL_WARMTH_OVER, 0, 1);
    }

    /** EU of heat a tick that brings the tower to full warmth. */
    static double heating(double celsius, double least, double perDegree) {
        return Math.max(0, least + FULL_WARMTH_OVER - celsius) * perDegree;
    }

    /** Worn out soil still grows a third. */
    static double soil(double fertility) {
        return (1 + 2 * fertility) / 3;
    }

    /** Fertility after a harvest. */
    static double after(double fertility, boolean sameKind, double worn, double rested) {
        return Mth.clamp(fertility + (sameKind ? -worn : rested), 0, 1);
    }
}
