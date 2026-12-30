package com.norwood.wfcore.power.heat;

public final class HeatSim {

    private HeatSim() {}

    public static double cool(double buffer, double share) {
        return Math.max(0, buffer - Math.max(buffer * share, 1));
    }

    public static double spin(double speed, double input, double inertia) {
        double next = speed + (input - speed) * inertia;
        return next < 0.01 && input < speed ? 0 : next;
    }

    /** Superheated steam made this tick: one mB high pressure in, one mB out. */
    public static int superheat(double heat, double heatPerMb, int steam, int room) {
        return Math.max(0, (int) Math.min(heat / heatPerMb, Math.min(steam, room)));
    }
}
