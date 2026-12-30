package com.norwood.wfcore.reactor.pile;

import java.util.Arrays;

/** Neutron flux, channel heat (°C), vent air and graphite fire of a pile. */
public final class PileSim {

    public static final double AMBIENT = 20;
    private static final double MAX_HEAT = 3000;
    /** The numbers of rods, heat and air are those of a pile of this depth and this many loaded channels. */
    private static final int DEPTH = 7, CHANNELS = 9;

    private final PileShape shape;
    private final int channels, length, vents;
    public final double[] heat;
    public final double[] air;
    /** Neutrons each channel made in the last tick. */
    public final double[] flux;
    /** Neutrons each slot made in the last tick. */
    public final double[] slotFlux;
    private final double[] incoming, columnFlux;
    private boolean burning;
    private int damage;

    /** Per slot numbers of the loaded rods; zero where empty. Slot {@code c * depth + i} is place {@code i} of channel {@code c}, front first. */
    public final double[] source;
    public final double[] reactivity;
    public final double[] heatPerNeutron;

    public PileSim(PileShape shape) {
        this.shape = shape;
        channels = shape.channels();
        length = shape.deep;
        vents = shape.vents();
        heat = new double[channels];
        air = new double[vents];
        flux = new double[channels];
        incoming = new double[channels];
        columnFlux = new double[shape.columns()];
        slotFlux = new double[shape.slots()];
        source = new double[shape.slots()];
        reactivity = new double[shape.slots()];
        heatPerNeutron = new double[shape.slots()];
        Arrays.fill(heat, AMBIENT);
    }

    public static double squirt(double x) {
        return Math.sqrt(x + 1 / ((x + 2) * (x + 2))) - 1 / (x + 2);
    }

    /**
     * @param transmission share of neutrons that passes one full bank of control rods
     * @param damping      factor on all neutrons passed on, 1 unless scrammed
     * @param spread       neutrons lost on the way through a pile larger than the first: rate of a rod ~ channels^(1 - spread)
     */
    public void react(double transmission, double damping, double spread) {
        Arrays.fill(columnFlux, 0);
        double mass = length / (double) DEPTH;
        int loaded = 0;
        for (int c = 0; c < channels; c++) {
            double in = incoming[c] / length, made = 0, warm = 0;
            boolean any = false;
            for (int slot = c * length; slot < (c + 1) * length; slot++) {
                double out = source[slot];
                if (reactivity[slot] > 0) out += squirt(in) * reactivity[slot];
                any |= source[slot] > 0 || reactivity[slot] > 0;
                slotFlux[slot] = out;
                made += out;
                warm += out * heatPerNeutron[slot];
            }
            heat[c] = Math.min(MAX_HEAT, heat[c] + warm / mass);
            flux[c] = made;
            columnFlux[shape.column(c)] += made;
            if (any) loaded++;
        }
        double kept = damping * Math.pow(CHANNELS / (double) Math.max(CHANNELS, loaded), spread);
        for (int c = 0, last = -1; c < channels; c++) {
            int own = shape.column(c);
            if (own == last) {
                incoming[c] = incoming[c - 1];
                continue;
            }
            last = own;
            double sum = columnFlux[own], left = 1, right = 1;
            for (int i = own - 1; i >= 0; i--) sum += columnFlux[i] * (left *= Math.pow(transmission, shape.bank(i)));
            for (int i = own + 1; i < columnFlux.length; i++) sum += columnFlux[i] * (right *= Math.pow(transmission, shape.bank(i - 1)));
            incoming[c] = sum * kept;
        }
    }

    /** Millibuckets the vents have room for. */
    public int airWanted(double capacity) {
        double want = 0;
        for (double buffered : air) want += Math.max(0, capacity - buffered);
        return (int) want;
    }

    /** Every vent gets the same share of what it lacks. */
    public void supplyAir(int amount, double capacity) {
        double share = Math.min(1, amount / Math.max(1, (double) airWanted(capacity)));
        for (int v = 0; v < vents; v++) air[v] += share * Math.max(0, capacity - air[v]);
    }

    /**
     * @param cooling share of channel heat one full vent removes per tick
     * @param feed    share of heat a full vent adds to a long burning fire per tick
     * @param feeding true once the fire is old enough for air to feed it
     * @return true while any vent blows
     */
    public boolean cool(double capacity, double use, double cooling, double passive, double feed, boolean feeding) {
        boolean blowing = false;
        double reach = DEPTH / (double) length;
        for (int v = 0; v < vents; v++) {
            if (air[v] <= 0 || capacity <= 0) continue;
            blowing = true;
            double share = Math.min(1, air[v] / capacity), factor = feeding ? 1 + share * feed * reach : Math.max(0, 1 - share * cooling * reach);
            for (int c = 0; c < channels; c++) {
                if (Math.abs(shape.channelY(c) - shape.ventY(v)) <= 1) heat[c] *= factor;
            }
            air[v] = Math.max(0, air[v] - Math.ceil(share * use));
        }
        for (int c = 0; c < channels; c++) heat[c] = Math.max(AMBIENT, Math.min(MAX_HEAT, heat[c] * (1 - passive)));
        return blowing;
    }

    /** One tick of graphite fire: lights above {@code ignition}, dies when all channels are below {@code extinguish}. */
    public void burn(double ignition, double extinguish, double burnHeat) {
        double highest = maxHeat();
        if (highest > ignition) burning = true;
        else if (highest < extinguish) burning = false;
        if (burning) {
            damage++;
            for (int c = 0; c < channels; c++) {
                if (heat[c] >= extinguish) heat[c] = Math.min(MAX_HEAT, heat[c] + burnHeat);
            }
        } else if (damage > 0) {
            damage--;
        }
    }

    public double maxHeat() {
        double highest = AMBIENT;
        for (double h : heat) highest = Math.max(highest, h);
        return highest;
    }

    public double totalFlux() {
        double total = 0;
        for (double f : flux) total += f;
        return total;
    }

    public boolean burning() {
        return burning;
    }

    /** Ticks of fire not yet recovered from. */
    public int damage() {
        return damage;
    }

    public void restoreFire(boolean burning, int damage) {
        this.burning = burning;
        this.damage = damage;
    }
}
