package com.norwood.wfcore.power.rtg;

/** Decay and output of radioisotope pellets. */
public final class RtgMath {

    public static final long TICKS_PER_DAY = 20L * 60 * 60 * 24;

    private RtgMath() {}

    /** Share of its fresh power a pellet has left, falling in a straight line from 1 to {@code endShare}. */
    public static double share(long used, long life, double endShare) {
        if (used >= life) return 0;
        return 1 - (1 - endShare) * used / life;
    }

    /** Whole EU/t of a hatch: what the pellets make, at most one amp of its tier. */
    public static long output(double pelletPower, long voltage) {
        return Math.min(voltage, (long) Math.floor(pelletPower + 1e-6));
    }
}
