package com.norwood.wfcore.power.gas_turbine;

import com.norwood.wfcore.power.turbine.FlowMatch;

/** Shaft of a gas turbine. Fuel and power are EU/t, temperatures °C. */
public final class GasTurbineSim {

    public enum Phase {
        OFF,
        STARTING,
        RUNNING,
        STOPPING
    }

    /**
     * @param air       most fuel that burns, EU/t
     * @param optimum   power of the turbine rotor at its matched flow
     * @param tempLimit flame temperature the turbine rotor survives
     * @param flame     flame temperature of the fuel
     * @param cold      output factor of the climate
     * @param tolerance share of the matched flow it may be off without loss
     */
    public record Spec(double air, double optimum, double efficiency, double idleShare, double tempLimit,
                       double flame, double cold, double tolerance) {

        /** Fuel flow above idle that matches the turbine rotor. */
        public double optimumFuel() {
            return optimum / efficiency;
        }
    }

    public record Rates(int startupTicks, int ignitionTicks, double spool, double rpm, double temp, double idleTemp,
                        double richTemp, double overfeedPenalty, double stressTicks, double exhaustShare) {}

    public static final double IDLE_RPM = 10;

    public Phase phase = Phase.OFF;
    public int counter;
    public double rpm, temp, spool, stress;
    public double power, heat;

    /** Fuel wanted this tick. */
    public double demand(Spec spec, Rates rates) {
        double idle = spec.air * spec.idleShare;
        return switch (phase) {
            case STARTING -> counter >= rates.ignitionTicks ? idle : 0;
            case RUNNING -> idle + spec.air * spool / 100;
            default -> 0;
        };
    }

    /**
     * @param run     the machine wants and is able to run
     * @param burned  fuel actually supplied of {@link #demand}
     * @param ambient °C
     */
    public void step(boolean run, double burned, Spec spec, Rates rates, double ambient, int throttle) {
        double demand = demand(spec, rates);
        power = 0;
        heat = 0;
        if ((phase == Phase.STARTING || phase == Phase.RUNNING) && (!run || burned < demand * 0.5)) stop();
        switch (phase) {
            case OFF -> {
                if (run) start();
            }
            case STARTING -> {
                counter++;
                heat = burned * rates.exhaustShare;
                int sweep = 20;
                if (counter <= sweep) {
                    rpm = 100.0 * counter / sweep;
                } else if (counter <= sweep * 2) {
                    rpm = 100.0 * (sweep * 2 - counter) / sweep;
                } else if (counter > rates.ignitionTicks) {
                    double done = (counter - rates.ignitionTicks) /
                            (double) Math.max(1, rates.startupTicks - rates.ignitionTicks);
                    rpm = IDLE_RPM * done;
                    temp = Math.max(temp, ambient + (rates.idleTemp - ambient) * done);
                }
                if (counter >= rates.startupTicks) {
                    phase = Phase.RUNNING;
                    rpm = IDLE_RPM;
                    spool = 0;
                }
            }
            case RUNNING -> {
                heat = burned * rates.exhaustShare;
                double fuel = Math.max(0, burned - spec.air * spec.idleShare);
                double burnable = Math.min(fuel, spec.air);
                double flow = burnable / spec.optimumFuel();
                double share = FlowMatch.effective(flow, 1, rates.overfeedPenalty, spec.tolerance);
                double wantedRpm = 0.9 * Math.min(100, spool);
                double caughtUp = wantedRpm <= 0 ? 0 : Math.min(1, (rpm - IDLE_RPM) / wantedRpm);
                power = spec.optimum * share * caughtUp * spec.cold;

                double target = rates.idleTemp + (spec.flame - rates.idleTemp) * burnable / spec.air +
                        rates.richTemp * Math.max(0, fuel / spec.air - 1);
                temp = approach(temp, target, rates.temp);
                rpm = approach(rpm, IDLE_RPM + wantedRpm, rates.rpm);
                spool = approach(spool, throttle, rates.spool);
            }
            case STOPPING -> {
                rpm = approach(rpm, 0, rates.rpm);
                temp = approach(temp, ambient, rates.temp);
                if (run) {
                    start();
                } else if (rpm <= 0 && temp <= ambient) {
                    phase = Phase.OFF;
                }
            }
        }
        if (temp > spec.tempLimit) {
            stress += (temp - spec.tempLimit) / 100 / rates.stressTicks;
        } else {
            stress = Math.max(0, stress - 0.5 / rates.stressTicks);
        }
    }

    private void start() {
        phase = Phase.STARTING;
        counter = 0;
    }

    public void stop() {
        if (phase != Phase.OFF) phase = Phase.STOPPING;
        spool = 0;
        counter = 0;
    }

    private static double approach(double value, double target, double step) {
        return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
    }
}
