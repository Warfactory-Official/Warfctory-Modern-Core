package com.norwood.wfcore.reactor.watz;

import java.util.Arrays;

/** Flux, heat (TU), wear and mud of one pellet segment. */
public final class WatzSim {

    public static final int SLOTS = 24;

    public static final int LINEAR = 1, ROOT = 2, LOG = 3, PASSIVE = 4, QUADRATIC = 5;

    /** One pellet slot, filled by the caller before each step. Absorbers have {@code absorption > 0}. */
    public static final class Pellet {

        public boolean active;
        public int function;
        public double passive, level, falloff, heat, mud, yield;
        /** Share of the flux an absorber catches. */
        public double absorption;
        /** Burnup added by the last step. */
        public double wear;
    }

    public final Pellet[] pellets = new Pellet[SLOTS];
    public double flux;
    public double heat;
    /** Mud made by the last step, mB. */
    public double mud;

    public WatzSim() {
        Arrays.setAll(pellets, i -> new Pellet());
    }

    /**
     * @param running    whether the pellets react; a stopped segment holds no flux
     * @param neighbours flux coming in from the segments above and below
     * @param rate       share of the gap to its new value the flux closes
     */
    public void step(boolean running, double neighbours, double rate) {
        mud = 0;
        double in = flux + neighbours, passed = 1, shares = 0;
        for (Pellet p : pellets) {
            p.wear = 0;
            if (!p.active) continue;
            in += p.passive;
            passed *= 1 - p.absorption;
            shares += p.absorption;
        }
        if (!running) {
            flux = 0;
            return;
        }
        double made = 0;
        for (Pellet p : pellets) {
            if (reacts(p)) made += burnt(p, in * passed, heat);
        }
        double emitted = flux + (made - flux) * rate, before = heat;
        for (Pellet p : pellets) {
            if (!p.active) continue;
            double used = p.absorption > 0 ? in * (1 - passed) * p.absorption / shares :
                    made > 0 ? burnt(p, in * passed, before) * emitted / made : 0;
            heat += p.heat * used;
            mud += p.mud * used;
            if (p.yield > 0) p.wear = used / p.yield;
        }
        flux = emitted;
    }

    private static boolean reacts(Pellet p) {
        return p.active && p.absorption <= 0;
    }

    private static double burnt(Pellet p, double in, double heat) {
        double divisor = p.falloff > 0 ? squirt(heat + p.falloff * p.falloff) / p.falloff : 1;
        return curve(p.function, p.level, in) / divisor;
    }

    private static double curve(int function, double level, double x) {
        return level * switch (function) {
            case LINEAR -> x;
            case ROOT -> squirt(x);
            case LOG -> Math.log10(x + 1);
            case PASSIVE -> 1;
            case QUADRATIC -> x * x;
            default -> throw new IllegalStateException("No pellet function " + function);
        };
    }

    /** Square root that never exceeds {@code x}. */
    private static double squirt(double x) {
        return Math.sqrt(x + 1 / ((x + 2) * (x + 2))) - 1 / (x + 2);
    }
}
