package com.norwood.wfcore.reactor.pwr;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Steady state of the game test cores under each coolant, with the default settings. */
class PwrCoolantBalanceTest {

    private static final double[][] FUELS = { { 0, 900, 156, 5 }, { 1, 22.5, 1, 7.5 }, { 0, 1_000, 174, 7.5 }, { 0, 900, 156, 7.5 },
            { 0, 750, 139, 5 } };
    private static final double WARNING = 0.7, KEPT = 0.97, MOST_HEAT = 100_000;
    private static final PwrSim.Coolant WATER = new PwrSim.Coolant(1, 1, 80);

    private static final String[] OUTER = { "NNHRHNN", "NNHNHNN", "NNNXNNN", "NNNHNNN", "NNXXXNN" };
    private static final String[] INNER = { "FFNFNFF", "FHHNHHF", "FNXRXNF", "XNNNNNX", "FNFFFNF" };
    private static final String[] MIDDLE = { "XFHFHFX", "HNFRFNH", "NHNQNHN", "NRNXNRN", "RNFFFNR" };

    private interface Filling {

        char at(int x, int y, int z);
    }

    /** {@code steam}: delivered EU/t; {@code hottest}: share of the limit. */
    private record State(double steam, double hottest) {}

    private static PwrSim.Layout layout(int wide, int tall, int deep, Filling filling) {
        PwrSim.Cell[][][] grid = new PwrSim.Cell[wide][tall][deep];
        for (int x = 0; x < wide; x++) {
            for (int y = 0; y < tall; y++) {
                for (int z = 0; z < deep; z++) {
                    grid[x][y][z] = switch (filling.at(x, y, z)) {
                        case 'F' -> PwrSim.Cell.FUEL;
                        case 'R' -> PwrSim.Cell.CONTROL;
                        case 'N' -> PwrSim.Cell.CHANNEL;
                        case 'X' -> PwrSim.Cell.HEATEX;
                        case 'H' -> PwrSim.Cell.HEATSINK;
                        case 'Q' -> PwrSim.Cell.SOURCE;
                        case 'P' -> PwrSim.Cell.REFLECTOR;
                        default -> PwrSim.Cell.EMPTY;
                    };
                }
            }
        }
        return PwrSim.analyse(grid, 80);
    }

    private static Filling repeated(int inside, String cells, int wide, int tall) {
        int deep = cells.length() / wide / tall, middle = inside / 2;
        return (x, y, z) -> x == middle && y == middle && z == middle ? 'Q' :
                cells.charAt(x % wide + wide * (y % tall) + wide * tall * (z % deep));
    }

    private static State steady(PwrSim.Layout layout, double[] fuel, double insertion, PwrSim.Coolant coolant) {
        double coverage = PwrSim.coverage(layout, 4), sources = layout.sources() * 20, flux = sources, output = 0;
        for (int i = 0; i < 4_000; i++) {
            output = PwrSim.fuelCurve((int) fuel[0], fuel[1], fuel[2], flux / layout.rods()) * layout.rods() *
                    PwrSim.reactivity(layout, insertion, coverage) * coolant.moderation();
            flux = sources + output;
        }
        double heat = output * fuel[3] * 0.01, approach = PwrSim.exchange(layout) / 60;
        double share = PwrSim.coolingShare(layout, 0.1 / 120, coolant.cooling(), PwrSim.scale(layout, 0.9));
        double capacity = PwrSim.scale(layout, 2.0 / 3), keep = 1 - 0.001 / 120;
        double coreCapacity = PwrSim.coreCapacity(layout, 12_000_000, 0.05, capacity), hullCapacity = 18_000_000 * capacity;
        double core = 0, hull = 0, taken = 0;
        for (int i = 0; i < 400_000; i++) {
            core += heat;
            double average = (core + hull) / 2;
            core -= (core - average) * approach;
            hull -= (hull - average) * approach;
            double cooling = hull * share;
            if (coolant != WATER) cooling = Math.min(cooling, MOST_HEAT);
            hull -= cooling;
            core *= keep;
            hull *= keep;
            if (i > 1_000 && Math.abs(cooling - taken) < 1e-10 * cooling) break;
            taken = cooling;
        }
        return new State(coolant == WATER ? taken : taken * KEPT, Math.max(core / coreCapacity, hull / hullCapacity));
    }

    /** Most steam of any fuel with the control rods as far out as the alarm allows. */
    private static double best(PwrSim.Layout layout, PwrSim.Coolant coolant) {
        double most = 0;
        for (double[] fuel : FUELS) {
            for (int in = 0; in <= 100; in++) {
                State state = steady(layout, fuel, in / 100.0, coolant);
                if (state.hottest() > WARNING) continue;
                most = Math.max(most, state.steam());
                break;
            }
        }
        return most;
    }

    @Test
    void coolantsKeepTheirPlace() {
        String[][] showcase = { OUTER, INNER, MIDDLE, INNER, OUTER };
        PwrSim.Layout[] cores = {
                layout(3, 3, 3, repeated(3, "FRPNHXNNPFFHFNFNFNFHFRFF", 4, 3)),
                layout(7, 5, 5, (x, y, z) -> showcase[z][y].charAt(x)),
                layout(14, 14, 14, repeated(14, "NNNXNNNNNNNNNNPNNNNNNNNNRHNPNF", 5, 3)) };
        String[] sizes = { "5x5x5", "9x7x7", "16x16x16" };
        StringBuilder table = new StringBuilder("size      | coolant | MEU rods out EU/t | hottest | best EU/t\n");
        for (int i = 0; i < cores.length; i++) {
            PwrSim.Layout core = cores[i];
            PwrSim.Coolant[] coolants = { WATER, PwrSim.Coolant.HEAVY_WATER, PwrSim.Coolant.SODIUM };
            String[] names = { "water", "heavy", "sodium" };
            double[] out = new double[3], best = new double[3];
            for (int c = 0; c < 3; c++) {
                State state = steady(core, FUELS[0], 0, coolants[c]);
                out[c] = state.steam();
                best[c] = best(core, coolants[c]);
                table.append("%-9s | %-7s | %17.0f | %6.0f%% | %9.0f%n".formatted(sizes[i], names[c], out[c], 100 * state.hottest(), best[c]));
                assertTrue(best[c] < 100_000 && out[c] < 100_000, sizes[i] + " " + names[c] + ": " + best[c]);
            }
            double heavy = out[1] / out[0];
            assertTrue(heavy > 1.17 && heavy < 1.3, sizes[i] + " heavy water against water: " + heavy);
            double sodium = best[2] / best[0];
            double least = core.volume() > 1_000 ? 1.04 : 1.11;
            assertTrue(sodium > least && sodium < 1.2, sizes[i] + " sodium against water: " + sodium);
        }
        State overheats = steady(cores[1], FUELS[3], 0, WATER), safe = steady(cores[1], FUELS[3], 0, PwrSim.Coolant.SODIUM);
        assertTrue(overheats.hottest() > WARNING && safe.hottest() < WARNING, "MOX " + overheats.hottest() + " / " + safe.hottest());
        System.out.println(table);
    }
}
