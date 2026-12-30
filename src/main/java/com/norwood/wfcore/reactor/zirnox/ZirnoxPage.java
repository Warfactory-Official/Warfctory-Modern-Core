package com.norwood.wfcore.reactor.zirnox;

import java.util.List;

import net.minecraft.nbt.CompoundTag;

import com.norwood.wfcore.screen.ScreenPages;
import com.norwood.wfcore.screen.ScreenPages.Button;

/** The reactor's page on a control screen: map of the rods left, readings right, warnings, log and state below. */
public final class ZirnoxPage {

    static final String ID = "zirnox";
    public static final int START = 0, STOP = 1, LESS = 2, MORE = 3;
    private static final int GRID = 7, READINGS = 28, KNOB = 5;

    private ZirnoxPage() {}

    /**
     * In cells.
     *
     * @param tile rows a rod takes; twice as many columns
     * @param main rows of the map
     * @param log  rows of the log, 0 = none
     */
    public record Plan(int columns, int rows, int tile, int main, int log) {

        /** Columns of the map. */
        public int split() {
            return 2 * GRID * tile + 2;
        }

        public boolean graph() {
            return main >= 15;
        }

        public int readings() {
            return graph() ? 7 : main - 1;
        }

        public int keys() {
            return graph() ? 3 : 1;
        }
    }

    /** Null = too small for more than the state and one number. */
    public static Plan plan(float width, float height) {
        int columns = ScreenPages.columns(width), rows = ScreenPages.rows(height), room = rows - 3;
        int tile = Math.min((room - 2) / GRID, (columns - READINGS - 2) / (2 * GRID));
        if (tile < 1) return null;
        int left = room - tile * GRID - 2, log = left < 3 ? 0 : Math.min(left, 6);
        return new Plan(columns, rows, tile, room - log, log);
    }

    static List<Button> buttons(CompoundTag data, float width, float height) {
        Plan plan = plan(width, height);
        if (plan == null) return List.of();
        int left = plan.split(), half = (plan.columns - left) / 2, keys = 1 + plan.main - plan.keys(), end = plan.columns - 2;
        return List.of(ScreenPages.cells(START, left, keys, half, plan.keys()),
                ScreenPages.cells(STOP, left + half, keys, plan.columns - left - half, plan.keys()),
                ScreenPages.cells(LESS, end - 2 * KNOB - 1, 5, KNOB, 1), ScreenPages.cells(MORE, end - KNOB, 5, KNOB, 1));
    }
}
