package com.norwood.wfcore.common.machine;

import java.util.function.DoubleUnaryOperator;

/**
 * Large Transformer conversion heat. Heat units = EU lost * {@link #HEAT_SCALE}; coolant heat per mB =
 * {@code heatCapacity * 2}. eta falls with T, loss heats T: past {@code k_air / (alpha * HEAT_SCALE)} EU/t the
 * loop diverges.
 */
public final class TransformerHeat {

    public static final double ETA_MAX = 0.98;
    public static final double ALPHA = 0.001;
    public static final double ETA_MIN = 0.05;
    public static final double T_AMB = 293;
    public static final double T_MAX = 493;
    public static final double K_AIR = 0.58;
    public static final double C = 41;
    public static final double HEAT_SCALE = 1.0 / 64;
    /** Coolant engages above {@code ambient + COOL_BAND}; light load spends none. */
    public static final double COOL_BAND = 2;
    /** Fraction of the excess heat content coolant tries to pull per tick. */
    public static final double COOL_PULL = 0.02;
    public static final double COOLANT_FACTOR = 2.0;

    private double ambient = T_AMB;
    private double temperature = T_AMB;

    /** Air around the transformer, kelvin. */
    public void ambient(double kelvin) {
        ambient = kelvin;
        temperature = Math.max(temperature, kelvin);
    }

    public double ambient() {
        return ambient;
    }

    public double temperature() {
        return temperature;
    }

    public void set(double kelvin) {
        temperature = Math.max(kelvin, ambient);
    }

    /** Falls with the rise over the ambient air. */
    public double eta() {
        return Math.max(ETA_MIN, ETA_MAX - ALPHA * (temperature - ambient));
    }

    public boolean overheated() {
        return temperature > T_MAX;
    }

    /** Heat units from {@code lostEu} converted away. */
    public static double heatOf(long lostEu) {
        return lostEu * HEAT_SCALE;
    }

    public double airLoss() {
        return K_AIR * (temperature - ambient);
    }

    /**
     * One tick. {@code coolant} receives the heat demand and drains fluid; returns heat actually removed.
     * Returns heat removed by coolant.
     */
    public double step(double qIn, DoubleUnaryOperator coolant) {
        double qAir = airLoss();
        double qCool = 0;
        double excess = temperature - ambient;
        if (excess > COOL_BAND) {
            double demand = Math.max(0, qIn - qAir + C * excess * COOL_PULL);
            if (demand > 0) qCool = coolant.applyAsDouble(demand);
        }
        temperature = Math.max(ambient, temperature + (qIn - qAir - qCool) / C);
        return qCool;
    }
}
