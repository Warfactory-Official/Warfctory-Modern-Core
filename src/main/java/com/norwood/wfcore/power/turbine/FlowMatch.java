package com.norwood.wfcore.power.turbine;

/** How well a flow suits a rotor. */
public final class FlowMatch {

    private FlowMatch() {}

    /**
     * Flow that does work: all of it within {@code tolerance} of the optimum; below, {@code flow^2} over the lower
     * edge; above, the upper edge less {@code penalty} per unit of relative overfeed.
     */
    public static double effective(double flow, double optimal, double penalty, double tolerance) {
        if (flow <= 0 || optimal <= 0) return 0;
        double least = optimal * (1 - tolerance), most = optimal * (1 + tolerance);
        if (flow < least) return flow * flow / least;
        return flow <= most ? flow : most * Math.max(0, 1 - (flow - most) / optimal * penalty);
    }
}
