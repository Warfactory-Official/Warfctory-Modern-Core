package com.norwood.wfcore.air;

/** 'S' controller, 'C' frost proof casing or hatch, 'A' frost proof casing, 'N' stainless casing, 'P' pipe casing, 'B' concrete, '#' air. */
final class AirShape {

    static final int WIDE = 13, HIGH = 9, DEEP = 8, MIDDLE = 6, WALL = 3;
    private static final int END = 5, BOX = -2, LAST = DEEP - 1 - WALL, ROOF = HIGH - 1, WALL_TOP = 6, TANKS_TOP = 5, HATCHES_TOP = 3;
    static final String[][] SLICES = new String[DEEP][HIGH];

    static {
        for (int back = 0; back < DEEP; back++) {
            for (int up = 0; up < HIGH; up++) {
                StringBuilder row = new StringBuilder();
                for (int side = 0; side < WIDE; side++) row.append(at(side - MIDDLE, up, back - WALL));
                SLICES[back][up] = row.toString();
            }
        }
    }

    private AirShape() {}

    private static char at(int side, int up, int z) {
        if (up == 0) return 'B';
        if (up == 1 && z == -1 && side == MIDDLE) return 'S';
        int out = Math.abs(side);
        if (out > END) return ' ';
        if (z == 0) return up <= WALL_TOP ? 'N' : ' ';
        if (z == -1) return up > WALL_TOP ? ' ' : out == END || up == 1 || up == WALL_TOP ? 'N' : '#';
        if (z == -2) return up == 1 ? '#' : ' ';
        if (z < 0) return ' ';
        if (side > BOX) return up <= TANKS_TOP ? '#' : ' ';
        if (up == ROOF) return 'A';
        if (side > -END && side < BOX && z > 1 && z < LAST) return 'P';
        return up <= HATCHES_TOP && (side == -END || z == LAST) ? 'C' : 'A';
    }
}
