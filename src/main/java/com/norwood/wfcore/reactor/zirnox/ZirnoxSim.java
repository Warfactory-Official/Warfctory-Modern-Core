package com.norwood.wfcore.reactor.zirnox;

/** Core heat, gas pressure and rod layout. Heat and pressure are in core units, not EU. */
public final class ZirnoxSim {

    public static final int SLOTS = 24;

    private static final int[][] NEIGHBOURS = {
            { 1, 7 }, { 0, 2, 8 }, { 1, 9 },
            { 4, 10 }, { 3, 5, 11 }, { 4, 6, 12 }, { 5, 13 },
            { 0, 8, 14 }, { 1, 7, 9, 15 }, { 2, 8, 16 },
            { 3, 11, 17 }, { 4, 10, 12, 18 }, { 5, 11, 13, 19 }, { 6, 12, 20 },
            { 7, 15, 21 }, { 8, 14, 16, 22 }, { 9, 15, 23 },
            { 10, 18 }, { 11, 17, 19 }, { 12, 18, 20 }, { 13, 19 },
            { 14, 22 }, { 15, 21, 23 }, { 16, 22 } };

    private ZirnoxSim() {}

    /**
     * Reactions of the rod in {@code slot} this tick: one per neighbouring fuel rod, plus its own unless it only
     * breeds.
     *
     * @param burners which slots hold a rod that feeds its neighbours
     */
    public static int reactions(int slot, boolean[] burners, boolean breeder) {
        int count = breeder ? 0 : 1;
        for (int other : NEIGHBOURS[slot]) {
            if (burners[other]) count++;
        }
        return count;
    }

    /** @param fill gas charge, 0 to 1 */
    public static double pressure(double heat, double fill, double coldPressure) {
        return fill * (coldPressure + heat);
    }

    /** Ticks spent over the limit; eases off as fast as it builds. */
    public static int strain(int strain, boolean over) {
        return Math.max(0, strain + (over ? 1 : -1));
    }

    /** Heat the gas carries to the boiler this tick. */
    public static double transfer(double heat, double pressure, double divisor, double coolingFactor) {
        return Math.min(heat, heat * pressure / divisor * coolingFactor);
    }
}
