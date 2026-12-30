package com.norwood.wfcore.reactor.research;

/** Flux exchange between the plates of the core. Flux is whole numbers, passed on slot by slot. */
public final class ResearchReactorSim {

    public static final int COLUMNS = 4, ROWS = 3, PLATES = COLUMNS * ROWS;
    private static final int[][] NEIGHBOURS = neighbours();

    /** How a plate answers the flux reaching it; the ordinal is the value of the fuel column. */
    public enum Reaction {

        LOGARITHM,
        SQUARE_ROOT,
        NEGATIVE_QUADRATIC,
        LINEAR,
        PASSIVE;

        int emit(int in, double reactivity) {
            double x = in;
            return (int) switch (this) {
                case LOGARITHM -> Math.log10(x + 1) * 0.5 * reactivity;
                case SQUARE_ROOT -> Math.sqrt(x) * reactivity / 10;
                case NEGATIVE_QUADRATIC -> Math.max((x - x * x / 10_000) / 100 * reactivity, 0);
                case LINEAR -> x / 100 * reactivity;
                case PASSIVE -> reactivity;
            };
        }
    }

    private final Reaction[] reactions = new Reaction[PLATES];
    private final double[] reactivity = new double[PLATES];
    private final int[] in = new int[PLATES];
    private final int[] worn = new int[PLATES];

    private static int[][] neighbours() {
        int[][] found = new int[PLATES][];
        for (int i = 0; i < PLATES; i++) {
            int slot = i;
            found[i] = java.util.stream.IntStream.range(0, PLATES)
                    .filter(j -> Math.abs(j % COLUMNS - slot % COLUMNS) + Math.abs(j / COLUMNS - slot / COLUMNS) == 1).toArray();
        }
        return found;
    }

    public void plate(int slot, Reaction reaction, double strength) {
        reactions[slot] = reaction;
        reactivity[slot] = strength;
    }

    public void empty(int slot) {
        reactions[slot] = null;
    }

    /**
     * One pass over the slots. With no transmission nothing reacts and pending flux stays.
     *
     * @param transmission share of the emitted flux that reaches the neighbours
     * @return flux emitted by fission; passive plates only drive the others
     */
    public int step(double transmission) {
        int total = 0;
        for (int i = 0; i < PLATES; i++) {
            worn[i] = 0;
            if (transmission <= 0) continue;
            if (reactions[i] == null) {
                in[i] = 0;
                continue;
            }
            int out = reactions[i].emit(in[i], reactivity[i]);
            worn[i] = reactions[i] == Reaction.PASSIVE ? out : in[i];
            in[i] = 0;
            if (reactions[i] != Reaction.PASSIVE) total += out;
            for (int j : NEIGHBOURS[i]) in[j] += (int) (out * transmission);
        }
        return total;
    }

    /** Life the last step took from the plate in {@code slot}. */
    public int wear(int slot) {
        return worn[slot];
    }

    public long[] pending() {
        long[] saved = new long[PLATES];
        for (int i = 0; i < PLATES; i++) saved[i] = in[i];
        return saved;
    }

    public void restore(long[] saved) {
        if (saved.length != PLATES) return;
        for (int i = 0; i < PLATES; i++) in[i] = (int) saved[i];
    }
}
