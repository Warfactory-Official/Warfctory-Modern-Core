package com.norwood.wfcore.bombcore;

/** Progress of one core's assembly. */
public final class CoreTuning {

    public static final int TOLERANCE = 7;
    public static final int STRAIN_LIMIT = 1200;
    public static final int DIAL_STEP = 2;

    int clock;
    int progress;
    int dial = 50;
    double strain;

    public double error(CoreTraits core) {
        return core.wanted(clock) - dial;
    }

    /** One stretch of {@code ticks} with both players at the bomb. */
    public void run(CoreTraits core, int ticks) {
        clock += ticks;
        if (Math.abs(error(core)) <= TOLERANCE) {
            progress += ticks;
            strain = Math.max(0, strain - ticks * 0.25);
        } else {
            strain += ticks * core.instability();
        }
    }

    public void turn(int steps) {
        dial = Math.clamp(dial + steps * DIAL_STEP, 0, 100);
    }

    /** Share of the attended time spent in tolerance. */
    public double quality() {
        return clock == 0 ? 0 : (double) progress / clock;
    }

    public boolean failed() {
        return strain >= STRAIN_LIMIT;
    }
}
