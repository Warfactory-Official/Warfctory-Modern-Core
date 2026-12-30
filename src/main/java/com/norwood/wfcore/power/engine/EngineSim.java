package com.norwood.wfcore.power.engine;

import java.util.Arrays;

/**
 * One four-stroke engine stepped as an aggregate once per tick. Fill the inputs, call {@link #step}, read the outputs.
 * Energy in EU, fluid in mB, angles in degrees before top dead centre.
 */
public final class EngineSim {

    private static final double AMBIENT = 20, HAIR = 1e-6;
    private static final double TICKS_PER_MINUTE = 1200;

    public static final class Rules {

        public double idleRpm = 300, maxRpm = 1200, rpmPerEu = 0.3, inertia = 0.02, referenceRpm = 600;
        public double advancePer100Rpm = 1, knockTolerance = 3, lateLoss = 0.025, earlyLoss = 0.01;
        public double wetHeating = 0.12, dryHeating = 0.9, thermalRate = 0.002;
        public double dryLubeWear = 40, dryCoolantWear = 5, overheatWear = 0.1, overpressureWear = 200, knockWear = 200;
        public double roughWear = 0.25;
        public double lubeMbPerCylinderRev = 0.001, coolantMbPerEu = 0.0005;
    }

    public final int size;
    public final boolean[] fitted;
    public final double[] heatLimit, pressureLimit;
    /** Factors of each cylinder: revs, work out of the same fuel, wear by knock; share of a fuel's dirt it shrugs off. */
    public final double[] revs, thrift, knockShare, cleanliness;
    /** Wear points each cylinder took in the last step. */
    public final double[] wear;

    /** Around the block. */
    public double air = AMBIENT;
    /** Wear factor of the fuel, and the degrees of early injection it takes beyond the rules' tolerance. */
    public double fuelDirt = 1, fuelKnockMargin;
    public double fuelEuPerMb, fuelTiming, timing, charge, efficiency = 1, bore = 1;
    public boolean lubricated, cooled;
    public int blown;

    public double rpm, temperature = AMBIENT;

    public double eu, knock, exhaust = AMBIENT;

    public EngineSim(int size) {
        this.size = size;
        fitted = new boolean[size];
        heatLimit = new double[size];
        pressureLimit = new double[size];
        revs = ones(size);
        thrift = ones(size);
        knockShare = ones(size);
        cleanliness = new double[size];
        wear = new double[size];
    }

    private static double[] ones(int size) {
        double[] all = new double[size];
        Arrays.fill(all, 1);
        return all;
    }

    private double mean(double[] trait) {
        double sum = 0;
        for (int i = 0; i < size; i++) {
            if (fitted[i]) sum += trait[i];
        }
        return sum / cylinders();
    }

    public int cylinders() {
        int count = 0;
        for (boolean one : fitted) {
            if (one) count++;
        }
        return count;
    }

    private double strokes(Rules rules) {
        return Math.max(rpm, rules.idleRpm) / TICKS_PER_MINUTE / 2;
    }

    public double idealTiming(Rules rules) {
        return fuelTiming + rules.advancePer100Rpm * (Math.max(rpm, rules.idleRpm) - rules.referenceRpm) / 100;
    }

    public double fuelNeed(Rules rules) {
        return cylinders() * strokes(rules) * charge;
    }

    public double lubeNeed(Rules rules) {
        return cylinders() * rpm * rules.lubeMbPerCylinderRev / 100;
    }

    public double coolantNeed(Rules rules) {
        return cylinders() * charge * fuelEuPerMb * rules.coolantMbPerEu * (rpm > 0 ? 1 : 0);
    }

    public void step(Rules rules, boolean firing) {
        int count = cylinders();
        eu = 0;
        knock = 0;
        double targetRpm = 0, targetTemperature = air, targetExhaust = AMBIENT;
        double error = timing - idealTiming(rules);
        double late = Math.max(0, -error);
        double stroke = charge * fuelEuPerMb / bore;
        firing &= count > 0;
        if (firing) {
            double timed = Math.max(0.2, 1 - (error < 0 ? late * rules.lateLoss : error * rules.earlyLoss));
            double work = stroke * timed * efficiency * mean(thrift);
            knock = Math.max(0, error - rules.knockTolerance - fuelKnockMargin - HAIR) / 10;
            targetRpm = Math.min(rules.maxRpm, (rules.idleRpm + work * rules.rpmPerEu) * mean(revs));
            eu = count * strokes(rules) * work * bore;
            targetTemperature = air + stroke * (1 + late * 0.06) * (cooled ? rules.wetHeating : rules.dryHeating);
            targetExhaust = 200 + stroke * 0.4 + late * 25;
        }
        rpm += (targetRpm - rpm) * rules.inertia;
        if (firing && rpm < rules.idleRpm) rpm = rules.idleRpm;
        if (rpm < 1) rpm = 0;
        temperature += (targetTemperature - temperature) * rules.thermalRate;
        exhaust += (targetExhaust - exhaust) * 0.05;

        double peak = stroke * (1 + Math.max(0, error) * 0.02);
        double rough = 1 + rules.roughWear * Integer.bitCount(blown);
        for (int i = 0; i < size; i++) {
            wear[i] = 0;
            if (!fitted[i] || !firing) continue;
            double w = 1 + (fuelDirt - 1) * (1 - cleanliness[i]);
            if (!lubricated) w *= rules.dryLubeWear;
            if (!cooled) w *= rules.dryCoolantWear;
            w += Math.max(0, temperature - heatLimit[i]) * rules.overheatWear;
            w += Math.max(0, peak / pressureLimit[i] - 1) * rules.overpressureWear;
            w += knock * rules.knockWear * knockShare[i];
            wear[i] = w * rough;
        }
    }
}
