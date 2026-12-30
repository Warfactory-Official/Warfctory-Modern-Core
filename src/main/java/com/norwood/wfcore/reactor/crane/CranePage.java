package com.norwood.wfcore.reactor.crane;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.CompoundTag;

import com.norwood.wfcore.screen.ScreenPages;
import com.norwood.wfcore.screen.ScreenPages.Button;

/** Console of the crane: rods of the chosen reactor left, readings, view from above and hand controls right. */
public final class CranePage {

    static final String ID = "rod_crane";
    public static final int SWAP = 0, LOAD = 1, UNLOAD = 2, AUTO = 3, CLEAR = 4;
    public static final int LEFT = 10, RIGHT = 11, AHEAD = 12, BACK = 13, DOWN = 14, UP = 15, GRAB = 16;
    /** First of the reactors, first of the rods. */
    public static final int REACTOR = 20, ROD = 100;
    /** Rod state of a position that has no channel. */
    public static final byte NO_CHANNEL = -3;
    static final int MOST_REACTORS = 8;
    private static final int RIGHT_SIDE = 40, PAD = 20, READINGS = 7, LEAST_ROWS = 17;

    private CranePage() {}

    /** In cells. {@code tile}: rows a rod takes, twice as many columns. */
    public record Plan(int columns, int rows, int grid, int tile) {

        public int main() {
            return rows - 2;
        }

        /** Columns of the rod map. */
        public int split() {
            return 2 * grid * tile + 2;
        }

        /** First row of the rods. */
        public int top() {
            return 1 + (main() - grid * tile) / 2;
        }

        public int below() {
            return 1 + READINGS;
        }

        /** Rows of the view and the hand controls. */
        public int viewRows() {
            return main() - READINGS - 1;
        }

        public int viewColumns() {
            return columns - split() - PAD;
        }
    }

    /** Null = too small for more than the state. */
    public static Plan plan(CompoundTag data, float width, float height) {
        int columns = ScreenPages.columns(width), rows = ScreenPages.rows(height), grid = Math.max(1, data.getInt("grid"));
        int tile = Math.min((rows - 4) / grid, (columns - RIGHT_SIDE - 2) / (2 * grid));
        return tile < 1 || rows < LEAST_ROWS ? null : new Plan(columns, rows, grid, tile);
    }

    static List<Button> buttons(CompoundTag data, float width, float height) {
        Plan plan = plan(data, width, height);
        if (plan == null) return List.of();
        List<Button> buttons = new ArrayList<>();
        int left = plan.split(), wide = plan.columns - left, keys = plan.main();
        for (int key = SWAP; key <= CLEAR; key++) {
            int from = left + key * wide / 5;
            buttons.add(ScreenPages.cells(key, from, keys, left + (key + 1) * wide / 5 - from, 1));
        }
        int pad = left + plan.viewColumns() + 2, row = plan.below() + (plan.viewRows() - 5) / 2;
        buttons.add(ScreenPages.cells(AHEAD, pad + 4, row, 3, 1));
        buttons.add(ScreenPages.cells(LEFT, pad, row + 2, 3, 1));
        buttons.add(ScreenPages.cells(RIGHT, pad + 8, row + 2, 3, 1));
        buttons.add(ScreenPages.cells(BACK, pad + 4, row + 4, 3, 1));
        buttons.add(ScreenPages.cells(UP, pad + 12, row, 4, 1));
        buttons.add(ScreenPages.cells(GRAB, pad + 12, row + 2, 4, 1));
        buttons.add(ScreenPages.cells(DOWN, pad + 12, row + 4, 4, 1));
        byte[] rods = data.getByteArray("rods");
        for (int i = 0; i < rods.length; i++) {
            if (rods[i] != NO_CHANNEL) {
                buttons.add(ScreenPages.cells(ROD + i, 1 + i % plan.grid * 2 * plan.tile, plan.top() + i / plan.grid * plan.tile, 2 * plan.tile, plan.tile));
            }
        }
        int[] reactors = data.getIntArray("reactors");
        for (int i = 0; i < reactors.length / 4; i++) {
            float[] at = inView(plan, reactors, i);
            buttons.add(new Button(REACTOR + i, at[0], at[1], at[2] - at[0], at[3] - at[1]));
        }
        return buttons;
    }

    /** Left, top, right, bottom on the page of box {@code i} of {@code boxes}: thousandths of the ground under the crane. */
    public static float[] inView(Plan plan, int[] boxes, int i) {
        float[] view = view(plan);
        float wide = view[2] - view[0], high = view[3] - view[1];
        return new float[] { view[0] + wide * boxes[4 * i] / 1000, view[1] + high * boxes[4 * i + 1] / 1000,
                view[0] + wide * boxes[4 * i + 2] / 1000, view[1] + high * boxes[4 * i + 3] / 1000 };
    }

    /** Inside of the view's frame. */
    public static float[] view(Plan plan) {
        float left = (plan.split() + 1) * ScreenPages.COLUMN, top = (plan.below() + 1) * ScreenPages.ROW;
        return new float[] { left, top, left + (plan.viewColumns() - 2) * ScreenPages.COLUMN, top + (plan.viewRows() - 2) * ScreenPages.ROW };
    }
}
