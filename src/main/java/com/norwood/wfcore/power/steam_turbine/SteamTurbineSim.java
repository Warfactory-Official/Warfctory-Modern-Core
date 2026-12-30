package com.norwood.wfcore.power.steam_turbine;

/**
 * Staged turbine maths. Stage 0 is the inlet (highest grade); each stage's exhaust is three times its flow in the grade
 * of the next one. Flows are mB/t of the stage's own grade.
 */
public final class SteamTurbineSim {

    public static final int EXPANSION = 3;

    /** Steam through each stage. */
    public final int[] flow;
    /** Part of {@link #flow} that must be drawn from the input hatches. */
    public final int[] drawn;
    /** Exhaust of stage {@code i} that no stage took. */
    public final int[] surplus;

    public SteamTurbineSim(int stages) {
        flow = new int[stages];
        drawn = new int[stages];
        surplus = new int[stages];
    }

    /**
     * @param optimal optimal flow per stage, 0 = no rotor
     * @param supply  steam waiting in the input hatches per stage grade
     * @param valve   inlet valve, 1 = optimal flow
     */
    public void admit(double[] optimal, int[] supply, double valve, double overfeed) {
        int above = 0;
        for (int i = 0; i < flow.length; i++) {
            int capacity = (int) Math.round(optimal[i] * overfeed);
            int taken = Math.min(above, capacity);
            if (i > 0) surplus[i - 1] = above - taken;
            drawn[i] = Math.max(0, Math.min(supply[i], (int) Math.round(Math.min(valve, overfeed) * optimal[i]) - taken));
            flow[i] = taken + drawn[i];
            above = i == flow.length - 1 ? 0 : flow[i] * EXPANSION;
        }
        surplus[flow.length - 1] = 0;
    }

    /** Steam flow and inertia relative to a rotor of 100 % power. */
    public static double size(int powerPercent, double exponent) {
        return Math.pow(powerPercent / 100.0, exponent);
    }

    /** Share of the stage's work that reaches the shaft; {@code loss} is the lost share at 100 % rotor efficiency. */
    public static double efficiency(int efficiencyPercent, double loss) {
        double ratio = efficiencyPercent / 100.0;
        return Math.max(0, 1 - loss / (ratio * ratio));
    }
}
