package com.norwood.wfcore.reactor.rbmk;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RbmkSimTest {

    private static RbmkSim.Params params(double tipSurge) {
        RbmkSim.Params p = new RbmkSim.Params();
        p.heatFlow = 0.2;
        p.coolInner = 0.1;
        p.coolOuter = 2.5;
        p.rodSpeed = 1.0 / 361;
        p.tipSurge = tipSurge;
        p.fluxRange = 5;
        p.heatProvision = 0.2;
        p.absorberHeat = 0.05;
        p.autoLow = 200;
        p.autoHigh = 800;
        return p;
    }

    private static RbmkSim.Fuel plutonium() {
        RbmkSim.Fuel fuel = new RbmkSim.Fuel();
        fuel.reactivity = 35;
        fuel.curve = RbmkSim.CURVE_SQRT;
        fuel.depletion = RbmkSim.DEPLETION_RAISING;
        fuel.neutrons = RbmkSim.NEUTRONS_SLOW;
        fuel.emitsFast = true;
        fuel.heat = 1;
        fuel.diffusion = 0.02;
        fuel.meltingPoint = 2744;
        fuel.life = 100_000_000;
        fuel.xenonGen = 0.005;
        fuel.xenonBurn = 2.0e-4;
        return fuel;
    }

    private static RbmkSim.Fuel source() {
        RbmkSim.Fuel fuel = new RbmkSim.Fuel();
        fuel.curve = RbmkSim.CURVE_PASSIVE;
        fuel.selfRate = 20;
        fuel.neutrons = RbmkSim.NEUTRONS_SLOW;
        fuel.heat = 0.035;
        fuel.diffusion = 0.5;
        fuel.meltingPoint = 700;
        fuel.life = 100_000_000;
        fuel.xenonBurn = 2.0e-4;
        return fuel;
    }

    /** Fuel on odd/odd columns with one source among them, control rods between, steam elsewhere; rods withdrawn. */
    private static RbmkSim core(double xenon) {
        RbmkSim sim = new RbmkSim();
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            int x = i % RbmkSim.WIDTH, z = i / RbmkSim.WIDTH;
            sim.type[i] = x % 2 == 1 && z % 2 == 1 ? RbmkSim.FUEL : (x + z) % 2 == 1 ? RbmkSim.CONTROL : RbmkSim.STEAM;
            sim.level[i] = 1;
            if (sim.type[i] != RbmkSim.FUEL) continue;
            if (x == 3 && z == 3) {
                sim.load(i, source(), 0, 0, 20, 20);
            } else {
                sim.load(i, plutonium(), 0, xenon, 20, 20);
            }
        }
        for (int g = 0; g < RbmkSim.GROUPS; g++) {
            sim.groupTarget[g] = 1;
        }
        return sim;
    }

    /** Runs dry or cooled, pressing AZ-5 once the core passes {@code az5}; returns the hottest it got. */
    private static double run(RbmkSim sim, double tipSurge, double cooling, double az5) {
        RbmkSim.Params p = params(tipSurge);
        boolean scram = false;
        double peak = 0;
        for (int t = 0; t < 4000 && peak <= 1500; t++) {
            scram |= sim.hottest() > az5;
            sim.tick(p, scram);
            sim.boiled(100, cooling);
            peak = Math.max(peak, sim.hottest());
        }
        return peak;
    }

    @Test
    void graphiteTipsMeltAPoisonedCore() {
        assertTrue(run(core(0.9), 0, 0, 900) < 1500);
        assertTrue(run(core(0.9), 3, 0, 900) > 1500);
    }

    @Test
    void cooledCoreSurvivesAz5() {
        RbmkSim sim = core(0);
        assertTrue(run(sim, 3, 1, 10_000) < 600);
        assertTrue(sim.totalFlux() > 100);
        assertTrue(run(sim, 3, 1, 0) < 600);
        assertTrue(sim.totalFlux() < 100);
    }

    @Test
    void theForecastIsWhatAz5Does() {
        RbmkSim sim = core(0.9);
        run(sim, 3, 0, 900);
        RbmkForecast forecast = new RbmkForecast(false);
        RbmkSim.Params p = params(3);
        double before = sim.hottest();
        int told = 0;
        for (int t = 0; t < 60; t++) told = forecast.step(sim, p, 100, 0, 0);
        assertTrue(sim.hottest() == before);
        double peak = 0;
        for (int t = 0; t < 600; t++) {
            sim.tick(p, true);
            peak = Math.max(peak, sim.hottest());
        }
        assertTrue(told == (int) peak);
    }

    @Test
    void theDryForecastIsWhatLateAz5Does() {
        RbmkSim sim = core(0);
        run(sim, 3, 1, 900);
        RbmkForecast forecast = new RbmkForecast(true);
        RbmkSim.Params p = params(3);
        p.voidGain = 0.1;
        int told = 0;
        for (int t = 0; t < 150; t++) told = forecast.step(sim, p, 0, 0, 0.01);
        double peak = 0;
        for (int t = 0; t < 6000; t++) {
            sim.voids = Math.min(1, sim.voids + 0.01);
            sim.tick(p, t >= 200);
            peak = Math.max(peak, sim.hottest());
        }
        assertTrue(told > 0 && told == (int) peak);
    }

    @Test
    void leversAndAz5RuleTheExample() {
        double open = exampleFlux(1, false), shut = exampleFlux(0, false), scrammed = exampleFlux(1, true);
        assertTrue(open > 2 * shut);
        assertTrue(scrammed < 1.1 * shut);
    }

    private static double exampleFlux(double lever, boolean scram) {
        RbmkSim sim = new RbmkSim();
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            sim.type[i] = RbmkShape.EXAMPLE.types[i];
            if (sim.type[i] == RbmkSim.FUEL) sim.load(i, i == 3 * RbmkSim.WIDTH + 3 ? source() : plutonium(), 0, 0, 20, 20);
        }
        for (int g = 0; g < RbmkSim.GROUPS; g++) sim.groupTarget[g] = lever;
        for (int t = 0; t < 4000; t++) {
            sim.tick(params(3), scram && t > 2000);
            sim.boiled(100, 1);
        }
        return sim.totalFlux();
    }

    private static RbmkSim.Fuel uranium() {
        RbmkSim.Fuel fuel = plutonium();
        fuel.reactivity = 20;
        fuel.curve = RbmkSim.CURVE_LOG;
        fuel.heat = 0.65;
        fuel.meltingPoint = 2865;
        fuel.life = 25_000_000;
        return fuel;
    }

    /** The example with uranium and rods half out loses its water after five minutes; AZ-5 follows {@code delay} ticks later. */
    private static double[] losesWater(double gain, int delay) {
        RbmkSim sim = new RbmkSim();
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            sim.type[i] = RbmkShape.EXAMPLE.types[i];
            if (sim.type[i] == RbmkSim.FUEL) sim.load(i, i == 3 * RbmkSim.WIDTH + 3 ? source() : uranium(), 0, 0, 20, 20);
        }
        for (int g = 0; g < RbmkSim.GROUPS; g++) sim.groupTarget[g] = 0.5;
        RbmkSim.Params p = params(3);
        p.voidGain = gain;
        double wet = 0, dry = 0, peak = 0;
        for (int t = -6000; t < 6000 && peak <= 1500; t++) {
            if (t == 0) wet = sim.totalFlux();
            if (t >= 0) sim.voids = Math.min(1, sim.voids + 0.01);
            if (t == 199) dry = sim.totalFlux();
            sim.tick(p, t >= delay);
            if (t < 0) sim.boiled(300, 1);
            else peak = Math.max(peak, sim.hottest());
        }
        return new double[] { dry / wet, peak };
    }

    @Test
    void lostWaterRaisesThePowerAndAz5InTimeSavesUranium() {
        double[] prompt = losesWater(0.1, 600);
        assertTrue(prompt[0] > 1.15);
        assertTrue(prompt[1] < 1500);
        assertTrue(losesWater(0.1, 6000)[1] > 1500);
    }

    @Test
    void dryCoreMeltsOnItsOwn() {
        assertTrue(run(core(0), 3, 0, 10_000) > 1500);
    }
}
