package com.norwood.wfcore.power.storage;

/** The arithmetic of storage wear, climate and pooled charge. */
public final class Wear {

    private Wear() {}

    /** Wear weight of one EU discharged at charge level {@code level} in {@code [0, 1]}. */
    public static double stress(double level, double atFull, double atEmpty, double exponent) {
        return atFull + (atEmpty - atFull) * Math.pow(1 - Math.clamp(level, 0, 1), exponent);
    }

    /** Capacity left of {@code nominal}; 0 once {@code wear} reaches 1. */
    public static long usable(long nominal, double wear, int refurbs, double floor, double loss) {
        if (wear >= 1) return 0;
        return (long) (nominal * Math.pow(1 - loss, refurbs) * (1 - wear * (1 - floor)));
    }

    /**
     * Wear added by {@code weightedEu} (discharged EU times stress). {@code life} = stress weighted full discharges a
     * battery of wear rate 1 survives.
     */
    public static double added(double weightedEu, double rate, double nominal, double life) {
        return weightedEu * rate / (nominal * life);
    }

    /** EU taken from the grid to store {@code stored} at a round trip loss of {@code loss}. */
    public static long taken(long stored, double loss) {
        return (long) Math.ceil(stored / (1 - loss));
    }

    /** EU that leak out of {@code stored} within {@code ticks}, at {@code perHour} of the stored energy an hour. */
    public static double leak(double stored, double perHour, long ticks) {
        return stored * (1 - Math.pow(1 - perHour, ticks / 72_000.0));
    }

    /** Factor of 1 at or above {@code below} degrees, falling per degree under it to {@code min}. */
    public static double cold(double temperature, double below, double perDegree, double min) {
        return temperature >= below ? 1 : Math.max(min, 1 - (below - temperature) * perDegree);
    }

    /** Factor of 1 at or under {@code above} degrees, rising per degree over it. */
    public static double heat(double temperature, double above, double perDegree) {
        return temperature <= above ? 1 : 1 + (temperature - above) * perDegree;
    }

    /**
     * Splits {@code amount} over {@code room} in proportion, no share above its room, the shares summing to exactly
     * {@code amount}. {@code amount} must not exceed the total room.
     */
    public static long[] split(long amount, long[] room) {
        double total = 0;
        for (long r : room) total += r;
        long[] out = new long[room.length];
        long left = amount;
        for (int i = 0; i < room.length && total > 0; i++) {
            out[i] = Math.min(Math.min((long) (amount * (room[i] / total)), room[i]), left);
            left -= out[i];
        }
        for (int i = 0; i < room.length && left > 0; i++) {
            long more = Math.min(room[i] - out[i], left);
            out[i] += more;
            left -= more;
        }
        if (left != 0) throw new IllegalArgumentException("no room for " + left + " of " + amount);
        return out;
    }
}
