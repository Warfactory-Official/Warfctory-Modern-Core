package com.norwood.wfcore.common.machine;

import java.util.Arrays;

/**
 * Missile assembly hall: the Rocket Assembly Hall at half its size. Bays between portal frames, a wall on the
 * controller's side, the other side and both ends open. A track lane runs along the open side.
 */
public final class MissileBuildingStructure {

    public static final int BAYS = 6, BAY = 5;
    public static final int LENGTH = BAYS * BAY + 1, HEIGHT = 8, WIDTH = 14;

    /** Columns and slices of the lane, ends excluded, and its height above the floor; the middle of a track in it. */
    public static final int LANE = 2, LANE_END = 7, LANE_FROM = 3, LANE_TO = 28, LANE_TOP = 6;
    public static final double TRACK = (LANE + LANE_END) / 2.0;

    /** Chars of {@link #SLICES}; {@link #CRANE_PATH} is kept clear, {@link #OPEN} is not checked. */
    public static final char OPEN = ' ', CRANE_PATH = '#', FLOOR = 'F', APRON = 'H', COLUMN = 'C', BEAM = 'B', PLINTH = 'P', WALL = 'W',
            ROOF = 'R', DECK = 'D', CONTROLLER = 'S';

    private static final int DECK_ROW = 2, RUNWAY_ROW = 5;

    /** {@code [slice, away from the controller's face][row, from the floor][column, towards the wall]}. */
    public static final String[][] SLICES = new String[LENGTH][];

    static {
        for (int z = 0; z < LENGTH; z++) {
            SLICES[z] = slice(z);
        }
    }

    private MissileBuildingStructure() {}

    private static String[] slice(int z) {
        boolean frame = z % BAY == 0;
        char[][] rows = new char[HEIGHT][WIDTH];
        for (char[] row : rows) {
            Arrays.fill(row, OPEN);
        }
        Arrays.fill(rows[0], z == 0 ? APRON : FLOOR);
        for (int y = RUNWAY_ROW; y < HEIGHT - 1; y++) {
            Arrays.fill(rows[y], 1, WIDTH - 1, CRANE_PATH);
        }
        for (int y = 1; y < HEIGHT - 1; y++) {
            rows[y][WIDTH - 1] = frame ? COLUMN : y < DECK_ROW ? PLINTH : WALL;
            if (frame) {
                rows[y][0] = COLUMN;
            }
        }
        if (frame) {
            Arrays.fill(rows[HEIGHT - 1], ROOF);
        }
        rows[HEIGHT - 1][0] = rows[HEIGHT - 1][WIDTH - 1] = BEAM;
        rows[DECK_ROW][WIDTH - 2] = DECK;
        rows[RUNWAY_ROW][1] = rows[RUNWAY_ROW][WIDTH - 2] = BEAM;
        if (z == 0) {
            rows[1][WIDTH - 1] = CONTROLLER;
        }
        return Arrays.stream(rows).map(String::new).toArray(String[]::new);
    }
}
