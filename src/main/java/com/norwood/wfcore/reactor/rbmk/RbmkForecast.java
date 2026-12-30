package com.norwood.wfcore.reactor.rbmk;

/** How hot the core would get if AZ-5 were pressed: a copy of it runs ahead, some ticks at a time. */
final class RbmkForecast {

    private static final int LENGTH = 600, STEPS = 10, DRY_LENGTH = 6000, DRY_STEPS = 40, REACTION = 200;

    private final RbmkSim copy = new RbmkSim();
    private final boolean dry;
    private int done;
    private double peak;
    private int result;

    /** @param dry the water is lost now and AZ-5 pressed ten seconds later, else AZ-5 now and the water keeps flowing */
    RbmkForecast(boolean dry) {
        this.dry = dry;
    }

    /**
     * One game tick's part of the work.
     *
     * @param share of the heat over {@code boilPoint} the steam channels get rid of each tick
     * @param voidStep share of the steam channels that runs empty each tick once the water is lost
     * @return hottest column of the last finished run, °C; 0 before the first
     */
    int step(RbmkSim core, RbmkSim.Params params, double boilPoint, double share, double voidStep) {
        if (done == 0) {
            copy.copyFrom(core);
            peak = 0;
        }
        int length = dry ? DRY_LENGTH : LENGTH, end = done + (dry ? DRY_STEPS : STEPS);
        for (; done < end; done++) {
            if (dry) copy.voids = Math.min(1, copy.voids + voidStep);
            copy.tick(params, !dry || done >= REACTION);
            if (!dry) copy.boiled(boilPoint, share);
            peak = Math.max(peak, copy.hottest());
        }
        if (done >= length) {
            done = 0;
            result = (int) peak;
        }
        return result;
    }
}
