package com.norwood.wfcore.glyphid;

/** 'S' controller, 'C' casing or hatch, 'N' casing, 'G' grating, 'X' gearbox, '#' air. */
final class FarmShape {

    static final int WIDE = 11, HIGH = 9, DEEP = 11, MIDDLE = 5, QUEEN = 4;
    private static final int LAST = DEEP - 1, FRONT_POST = 1, BACK_POST = DEEP - 2, BEAM = 5;
    static final String[][] SLICES = new String[DEEP][HIGH];

    static {
        for (int back = 0; back < DEEP; back++) {
            for (int up = 0; up < HIGH; up++) {
                StringBuilder row = new StringBuilder();
                for (int side = 0; side < WIDE; side++) row.append(at(side - MIDDLE, up, back));
                SLICES[back][up] = row.toString();
            }
        }
    }

    private FarmShape() {}

    private static char at(int side, int up, int back) {
        int out = Math.abs(side);
        boolean wall = out == MIDDLE, framed = back >= FRONT_POST && back <= BACK_POST;
        if (up == 0) return wall || back == 0 || back == LAST ? 'C' : out <= 3 && back >= 2 && back <= 8 ? 'G' : 'N';
        if (up == 1 && back == 0) return side == 3 ? 'S' : ' ';
        if (!framed) return ' ';
        boolean post = wall && (back == FRONT_POST || back == BACK_POST);
        if (up == HIGH - 1) return out <= 1 && back >= 2 && back <= 4 ? 'X' : wall || back == FRONT_POST || back == BEAM || back == BACK_POST ? 'N' : ' ';
        if (post) return 'N';
        if (wall) return up == 1 ? back == BEAM ? 'X' : 'C' : ' ';
        return back == FRONT_POST || back == BACK_POST ? ' ' : '#';
    }
}
