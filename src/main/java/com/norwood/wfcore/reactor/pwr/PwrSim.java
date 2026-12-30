package com.norwood.wfcore.reactor.pwr;

/** Core layout and kinetics of the pressurised water reactor. Heat is in EU. */
public final class PwrSim {

    public enum Cell {
        EMPTY,
        FUEL,
        CONTROL,
        CHANNEL,
        HEATEX,
        HEATSINK,
        SOURCE,
        REFLECTOR
    }

    /** Default numbers of the closed loop coolants. */
    public record Coolant(double moderation, double cooling, double heatPerMb) {

        public static final Coolant HEAVY_WATER = new Coolant(1.21, 1.2, 80);
        public static final Coolant SODIUM = new Coolant(1, 1.35, 160);
    }

    /**
     * What the interior holds. {@code connections} are clear of control rods, {@code controlled} run through one.
     * {@code controlColumns}: at {@code x + width * z}, 1 per column with a control rod. {@code volume}: cells inside.
     */
    public record Layout(int rods, int connections, int controlled, int heatex, int channels, int sinks, int sources,
                         int controls, byte[] controlColumns, int volume) {

        public static final Layout NONE = new Layout(0, 0, 0, 0, 0, 0, 0, 0, new byte[0], REFERENCE_VOLUME);

        public boolean runnable() {
            return rods > 0 && sources > 0 && controls > 0;
        }

        public int coolantRods() {
            return Math.max(1, rods + (sinks + 3) / 4);
        }
    }

    /** Cells of the 7 x 5 x 5 core for which the settings of heat and cooling hold. */
    public static final int REFERENCE_VOLUME = 175;
    private static final int REACH = 15;
    private static final int[][] DIRECTIONS = { { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 }, { 0, 0, 1 },
            { 0, 0, -1 } };

    private PwrSim() {}

    /**
     * @param grid     {@code grid[x][y][z]}
     * @param maxSinks heat sinks that count in a core of the reference volume
     */
    public static Layout analyse(Cell[][][] grid, int maxSinks) {
        int[] count = new int[Cell.values().length];
        int free = 0, controlled = 0;
        byte[] columns = new byte[grid.length * grid[0][0].length];
        for (int x = 0; x < grid.length; x++) {
            for (int y = 0; y < grid[x].length; y++) {
                for (int z = 0; z < grid[x][y].length; z++) {
                    Cell cell = grid[x][y][z];
                    count[cell.ordinal()]++;
                    if (cell == Cell.CONTROL) columns[x + grid.length * z] = 1;
                    if (cell != Cell.FUEL) continue;
                    for (int[] d : DIRECTIONS) {
                        int hit = trace(grid, x, y, z, d);
                        if (hit > 0) free += hit;
                        else controlled -= hit;
                    }
                }
            }
        }
        int volume = grid.length * grid[0].length * grid[0][0].length;
        return new Layout(count[Cell.FUEL.ordinal()], free / 2, controlled / 2, count[Cell.HEATEX.ordinal()],
                count[Cell.CHANNEL.ordinal()], Math.min(count[Cell.HEATSINK.ordinal()], maxSinks * volume / REFERENCE_VOLUME),
                count[Cell.SOURCE.ordinal()], count[Cell.CONTROL.ordinal()], columns, volume);
    }

    /** Weight of the connection along {@code d}, negative when a control rod is in the way. */
    private static int trace(Cell[][][] grid, int x, int y, int z, int[] d) {
        int sign = 1;
        for (int i = 1; i <= REACH; i++) {
            int a = x + d[0] * i, b = y + d[1] * i, c = z + d[2] * i;
            if (a < 0 || b < 0 || c < 0 || a >= grid.length || b >= grid[a].length || c >= grid[a][b].length) return 0;
            switch (grid[a][b][c]) {
                case EMPTY -> {
                    return 0;
                }
                case CONTROL -> sign = -1;
                case FUEL -> {
                    return sign;
                }
                case REFLECTOR -> {
                    return 2 * sign;
                }
                default -> {}
            }
        }
        return 0;
    }

    /** Share of the fuel channels that the control channels can shut down. */
    public static double coverage(Layout layout, double fuelPerControl) {
        return layout.rods == 0 ? 0 : Math.min(1, layout.controls * fuelPerControl / layout.rods);
    }

    /** Flux gain of the lattice. {@code insertion}: 0 rods out, 1 rods in. */
    public static double reactivity(Layout layout, double insertion, double coverage) {
        double n = layout.connections * (1 - insertion * coverage) + layout.controlled * (1 - insertion);
        double blend = 1 - Math.exp(-n / 300);
        return n / 10 * (1 - blend) + n / 150 * blend;
    }

    /** Output of one rod. {@code function}: 0 logarithmic, 1 square root. */
    public static double fuelCurve(int function, double reactivity, double divisor, double fluxPerRod) {
        double x = fluxPerRod / divisor;
        if (function == 0) return Math.log10(x + 1) * reactivity;
        double pole = 1 / (x + 2);
        return (Math.sqrt(x + pole * pole) - pole) * reactivity;
    }

    /** Fraction of the gap between core and hull heat the exchangers close each tick. */
    public static double exchange(Layout layout) {
        return (1 - Math.exp(-(layout.heatex * 5.0 / layout.coolantRods()) / 2)) / 2;
    }

    /** Heat this vessel holds at the same temperature, against the reference core. */
    public static double scale(Layout layout, double exponent) {
        return Math.pow((double) layout.volume / REFERENCE_VOLUME, exponent);
    }

    /** Fraction of hull heat the coolant channels take each tick: by temperature, whatever {@code scale} the vessel has. */
    public static double coolingShare(Layout layout, double perChannel, double coolingFactor, double scale) {
        return Math.min(1, (double) layout.channels / layout.coolantRods() * perChannel) * coolingFactor / scale;
    }

    /** A sink counts by its share of the core. */
    public static double coreCapacity(Layout layout, double base, double perSink, double scale) {
        return base * scale * (1 + layout.sinks * perSink * REFERENCE_VOLUME / layout.volume);
    }
}
