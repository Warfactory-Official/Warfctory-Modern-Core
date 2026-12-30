package com.norwood.wfcore.reactor.rbmk;

/** The column grid of an RBMK core. Temperatures in °C, rod level 0 inserted to 1 withdrawn, xenon and burnup 0 to 1. */
public final class RbmkSim {

    public static final int WIDTH = 15;
    public static final int SIZE = WIDTH * WIDTH;
    public static final int GROUPS = 5;

    public static final byte NONE = 0, BLANK = 1, FUEL = 2, STEAM = 3, CONTROL = 4, AUTO = 5, MODERATOR = 6, REFLECTOR = 7,
            ABSORBER = 8, COOLER = 9, IRRADIATION = 10;

    public static final int CURVE_LOG = 0, CURVE_PLATEAU = 1, CURVE_SQRT = 2, CURVE_LINEAR = 3, CURVE_ARCH = 4,
            CURVE_SIGMOID = 5, CURVE_QUADRATIC = 6, CURVE_PASSIVE = 7;
    public static final int DEPLETION_LINEAR = 0, DEPLETION_STATIC = 1, DEPLETION_BOOSTED = 2, DEPLETION_RAISING = 3,
            DEPLETION_GENTLE = 4;
    public static final int NEUTRONS_ANY = 0, NEUTRONS_SLOW = 1, NEUTRONS_FAST = 2;

    static final double AMBIENT = 20;
    private static final double HEAT_CAP = 10_000;
    private static final double FAST_LOSS = 0.8;
    private static final int[] DX = { 1, -1, 0, 0 }, DZ = { 0, 0, 1, -1 };

    public static final class Params {

        public double heatFlow, coolInner, coolOuter, rodSpeed, tipSurge, coolerRate, autoLow, autoHigh;
        public double heatProvision, absorberHeat;
        /** Extra neutrons, as a share, of a core whose steam channels are empty. */
        public double voidGain;
        public int fluxRange;
        /** 1 with a sound plant, scales passive and cooler cooling. */
        public double cooling = 1;
    }

    public static final class Fuel {

        public double reactivity, selfRate, heat, diffusion, meltingPoint, life, xenonGen, xenonBurn;
        public int curve, depletion, neutrons;
        public boolean emitsFast;
    }

    public final byte[] type = new byte[SIZE];
    public final byte[] group = new byte[SIZE];
    public final double[] heat = new double[SIZE];
    public final double[] level = new double[SIZE];
    public final double[] start = new double[SIZE];
    public final double[] groupTarget = new double[GROUPS];

    public final Fuel[] fuel = new Fuel[SIZE];
    public final double[] burnup = new double[SIZE];
    public final double[] xenon = new double[SIZE];
    public final double[] core = new double[SIZE];
    public final double[] skin = new double[SIZE];
    /** Flux a column burned in the last step. */
    public final double[] flux = new double[SIZE];
    /** Irradiation channels that hold something to irradiate; the others let neutrons through. */
    public final boolean[] irradiating = new boolean[SIZE];
    /** Useful flux an irradiation channel took in the last step. */
    public final double[] irradiated = new double[SIZE];

    /** Share of the steam channels' water that is gone. */
    public double voids;

    private final double[] incoming = new double[SIZE];
    private final double[] incomingFast = new double[SIZE];
    private final double[] emitted = new double[SIZE];
    private final double[] target = new double[SIZE];
    private final double[] effective = new double[SIZE];

    public RbmkSim() {
        for (int i = 0; i < SIZE; i++) {
            heat[i] = AMBIENT;
        }
    }

    void copyFrom(RbmkSim other) {
        System.arraycopy(other.type, 0, type, 0, SIZE);
        System.arraycopy(other.group, 0, group, 0, SIZE);
        System.arraycopy(other.fuel, 0, fuel, 0, SIZE);
        System.arraycopy(other.irradiating, 0, irradiating, 0, SIZE);
        System.arraycopy(other.groupTarget, 0, groupTarget, 0, GROUPS);
        voids = other.voids;
        double[][] from = other.columns(), to = columns();
        for (int i = 0; i < from.length; i++) System.arraycopy(from[i], 0, to[i], 0, SIZE);
    }

    private double[][] columns() {
        return new double[][] { heat, level, start, burnup, xenon, core, skin, flux, irradiated, incoming, incomingFast, emitted, target, effective };
    }

    public void load(int i, Fuel spec, double burnup, double xenon, double core, double skin) {
        fuel[i] = spec;
        this.burnup[i] = burnup;
        this.xenon[i] = xenon;
        this.core[i] = core;
        this.skin[i] = skin;
    }

    public void unload(int i) {
        fuel[i] = null;
        flux[i] = 0;
    }

    /** One game tick. A scram drives every rod in. */
    public void tick(Params p, boolean scram) {
        moveRods(p, scram);
        burn(p);
        spread(p);
        conduct(p);
        cool(p);
    }

    private void moveRods(Params p, boolean scram) {
        for (int i = 0; i < SIZE; i++) {
            byte t = type[i];
            if (t != CONTROL && t != AUTO) continue;
            double want = 0;
            if (!scram) {
                if (t == CONTROL) {
                    want = groupTarget[group[i]];
                } else {
                    want = clamp((p.autoHigh - heat[i]) / Math.max(1, p.autoHigh - p.autoLow), 0, 1);
                }
            }
            // the surge is measured from where this movement began
            if (want != target[i]) {
                start[i] = level[i];
                target[i] = want;
            }
            level[i] = want > level[i] ? Math.min(want, level[i] + p.rodSpeed) : Math.max(want, level[i] - p.rodSpeed);
            double surge = 0;
            if (t == CONTROL && want < start[i] && Math.abs(level[i] - want) > 0.01) {
                surge = Math.sin(Math.pow(1 - level[i], 15) * Math.PI) * (start[i] - want) * p.tipSurge;
            }
            effective[i] = level[i] + surge;
        }
    }

    private void burn(Params p) {
        double more = 1 + p.voidGain * voids;
        for (int i = 0; i < SIZE; i++) {
            Fuel f = fuel[i];
            double q = incoming[i];
            double fast = incomingFast[i];
            incoming[i] = 0;
            incomingFast[i] = 0;
            emitted[i] = 0;
            flux[i] = 0;
            irradiated[i] = 0;
            if (f == null || type[i] != FUEL) continue;
            double slow = q - fast;
            double in = f.selfRate + switch (f.neutrons) {
                case NEUTRONS_SLOW -> slow + fast * 0.5;
                case NEUTRONS_FAST -> fast + slow * 0.3;
                default -> q;
            };
            // poisoning uses the level from before this tick's burn-off
            double poison = xenon[i];
            double burned = f.xenonBurn * in * in;
            in *= 1 - poison;
            xenon[i] = clamp(poison - burned + f.xenonGen * in, 0, 1);
            double out = reactivity(f, in, clamp(1 - burnup[i], 0, 1)) * (f.curve == CURVE_PASSIVE ? 1 : more);
            burnup[i] = Math.min(1, burnup[i] + in / f.life);
            flux[i] = in;
            emitted[i] = out;
            core[i] = clamp(core[i] + out * f.heat, AMBIENT, 1_000_000);

            if (core[i] > skin[i]) {
                double drift = (core[i] - skin[i]) / 2 * f.diffusion;
                core[i] -= drift;
                skin[i] += drift;
            }
            if (skin[i] > f.meltingPoint) {
                double mean = (core[i] + skin[i] + heat[i]) / 3;
                core[i] = skin[i] = heat[i] = mean;
            } else if (skin[i] > heat[i]) {
                double give = (skin[i] - heat[i]) / 2 * p.heatProvision;
                skin[i] -= give;
                heat[i] += give;
            }
            heat[i] = Math.min(HEAT_CAP, heat[i]);
        }
    }

    private static double reactivity(Fuel f, double in, double enrichment) {
        if (f.curve == CURVE_PASSIVE) return f.selfRate * enrichment;
        double x = in * switch (f.depletion) {
            case DEPLETION_STATIC -> 1;
            case DEPLETION_BOOSTED -> enrichment + Math.sin((enrichment - 1) * (enrichment - 1) * Math.PI);
            case DEPLETION_RAISING -> enrichment + Math.sin(enrichment * Math.PI) / 2;
            case DEPLETION_GENTLE -> enrichment + Math.sin(enrichment * Math.PI) / 3;
            default -> enrichment;
        };
        return f.reactivity * switch (f.curve) {
            case CURVE_LOG -> Math.log10(x + 1) * 0.5;
            case CURVE_PLATEAU -> 1 - Math.exp(-x / 25);
            case CURVE_SQRT -> Math.sqrt(x) / 10;
            case CURVE_ARCH -> Math.max(x - x * x / 10_000, 0) / 100;
            case CURVE_SIGMOID -> 1 / (1 + Math.exp(-(x - 50) / 10));
            case CURVE_QUADRATIC -> x * x / 10_000;
            default -> x / 100;
        };
    }

    private void spread(Params p) {
        for (int i = 0; i < SIZE; i++) {
            if (emitted[i] <= 0) continue;
            for (int d = 0; d < 4; d++) {
                stream(p, i, d, emitted[i], fuel[i].emitsFast ? 1 : 0);
            }
        }
    }

    private void stream(Params p, int origin, int d, double quantity, double fastShare) {
        int x = origin % WIDTH, z = origin / WIDTH;
        for (int step = 0; step < p.fluxRange; step++) {
            x += DX[d];
            z += DZ[d];
            if (x < 0 || z < 0 || x >= WIDTH || z >= WIDTH) return;
            int n = z * WIDTH + x;
            switch (type[n]) {
                case NONE -> {
                    return;
                }
                case ABSORBER -> {
                    heat[n] += p.absorberHeat * quantity;
                    return;
                }
                case FUEL -> {
                    if (fuel[n] != null) {
                        receive(n, quantity, fastShare);
                        return;
                    }
                }
                case IRRADIATION -> {
                    if (irradiating[n]) {
                        irradiated[n] += quantity * (1 - FAST_LOSS * fastShare);
                        return;
                    }
                }
                case MODERATOR -> fastShare = 0;
                case CONTROL, AUTO -> {
                    if (level[n] <= 0) return;
                    quantity *= effective[n];
                }
                case REFLECTOR -> {
                    receive(origin, quantity, fastShare);
                    return;
                }
                default -> {}
            }
        }
    }

    private void receive(int i, double quantity, double fastShare) {
        incoming[i] += quantity;
        incomingFast[i] += quantity * fastShare;
    }

    private void conduct(Params p) {
        for (int i = 0; i < SIZE; i++) {
            if (type[i] == NONE) continue;
            int x = i % WIDTH;
            int west = x > 0 && type[i - 1] != NONE ? i - 1 : -1;
            int east = x < WIDTH - 1 && type[i + 1] != NONE ? i + 1 : -1;
            int north = i >= WIDTH && type[i - WIDTH] != NONE ? i - WIDTH : -1;
            int south = i < SIZE - WIDTH && type[i + WIDTH] != NONE ? i + WIDTH : -1;
            double sum = heat[i];
            int members = 1;
            if (west >= 0) { sum += heat[west]; members++; }
            if (east >= 0) { sum += heat[east]; members++; }
            if (north >= 0) { sum += heat[north]; members++; }
            if (south >= 0) { sum += heat[south]; members++; }
            double mean = sum / members;
            heat[i] += (mean - heat[i]) * p.heatFlow;
            if (west >= 0) heat[west] += (mean - heat[west]) * p.heatFlow;
            if (east >= 0) heat[east] += (mean - heat[east]) * p.heatFlow;
            if (north >= 0) heat[north] += (mean - heat[north]) * p.heatFlow;
            if (south >= 0) heat[south] += (mean - heat[south]) * p.heatFlow;
            double passive = p.coolInner + (p.coolOuter - p.coolInner) * (5 - members) / 4;
            heat[i] = Math.max(AMBIENT, heat[i] - passive * p.cooling);
        }
    }

    // TODO coolant fluid; coolers run without one
    private void cool(Params p) {
        double rate = p.coolerRate * p.cooling;
        for (int i = 0; i < SIZE; i++) {
            if (type[i] != COOLER) continue;
            int cx = i % WIDTH, cz = i / WIDTH;
            for (int z = Math.max(0, cz - 2); z <= Math.min(WIDTH - 1, cz + 2); z++) {
                for (int x = Math.max(0, cx - 2); x <= Math.min(WIDTH - 1, cx + 2); x++) {
                    int n = z * WIDTH + x;
                    heat[n] = Math.max(AMBIENT, heat[n] - rate);
                }
            }
        }
    }

    /** Degrees above {@code boilPoint} held by all steam channels together. */
    public double boilable(double boilPoint) {
        double total = 0;
        for (int i = 0; i < SIZE; i++) {
            if (type[i] == STEAM) total += Math.max(0, heat[i] - boilPoint);
        }
        return total;
    }

    /** Takes {@code share} (0 to 1) of {@link #boilable} out of the steam channels. */
    public void boiled(double boilPoint, double share) {
        for (int i = 0; i < SIZE; i++) {
            if (type[i] == STEAM) heat[i] -= Math.max(0, heat[i] - boilPoint) * share;
        }
    }

    public double hottest() {
        double max = AMBIENT;
        for (int i = 0; i < SIZE; i++) {
            max = Math.max(max, heat[i]);
        }
        return max;
    }

    public double totalFlux() {
        double total = 0;
        for (int i = 0; i < SIZE; i++) {
            total += flux[i];
        }
        return total;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
