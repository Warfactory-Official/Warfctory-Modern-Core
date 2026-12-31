package com.norwood.wfcore.air;

import net.minecraft.util.Mth;

/** Airflow and product of the air collector. Shares, 1 = full. */
final class AirSim {

    private AirSim() {}

    /** What a filter lets through. @param clogged share left with a full filter */
    static double open(double dirt, double clogged) {
        return 1 - (1 - clogged) * dirt * dirt;
    }

    /** Density {@code height} blocks over the sea. */
    static double density(double height, double scale, double least) {
        return Math.max(least, Math.exp(-Math.max(0, height) / scale));
    }

    /** Share of the air that becomes product: all at the first cut, {@code purest} at the last. */
    static double taken(int cut, int cuts, double purest) {
        return Mth.lerp((cut - 1) / (cuts - 1.0), 1, purest);
    }

    /** Dust with {@code smokers} fires near, on top of the {@code site}'s. */
    static double dust(double site, int smokers, double each, double most) {
        return Math.min(most, site * (1 + each * smokers));
    }

    /** On the power for cold. */
    static double climate(double celsius, double perDegree, double most) {
        return 1 + Mth.clamp((celsius - 20) * perDegree, -most, most);
    }
}
