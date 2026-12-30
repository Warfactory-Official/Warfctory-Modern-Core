package com.norwood.wfcore.power.greenhouse;

/** 'S' controller, 'B' concrete, 'C' casing or hatch, 'G' glass, 'R' roof, '#' air. */
final class GreenhouseShape {

    static final int WIDE = 9, HIGH = 14, MIDDLE = 4;
    static final String HIDDEN = "GR";
    static final String[][] SLICES = new String[WIDE][HIGH];

    static {
        for (int back = 0; back < WIDE; back++) {
            for (int up = 0; up < HIGH; up++) {
                StringBuilder row = new StringBuilder();
                for (int side = 0; side < WIDE; side++) row.append(at(Math.abs(side - MIDDLE), up, Math.abs(back - MIDDLE), side == MIDDLE && back == 1));
                SLICES[back][up] = row.toString();
            }
        }
    }

    private GreenhouseShape() {}

    private static char at(int x, int up, int z, boolean front) {
        int out = Math.max(x, z);
        boolean round = out <= 3 && x + z <= 5;
        if (up == 0) return x + z <= 6 ? 'B' : ' ';
        if (up == 1) return front ? 'S' : round ? 'C' : ' ';
        if (up < 11) return !round ? ' ' : out == 3 ? 'G' : '#';
        return up == 11 ? round ? 'R' : ' ' : out <= 1 ? 'R' : ' ';
    }
}
