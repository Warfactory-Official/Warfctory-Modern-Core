package com.norwood.wfcore.glyphid;

import java.util.Arrays;

/** Slices from the controller's end to the other; two for each pod. 'S' controller, 'C' casing or hatch, 'N' casing, 'G' grating, '#' air. */
final class IncubatorShape {

    static final int LEAST = 2, MOST = 8;
    /** Rows from the ground up, blocks front to back. */
    static final String[] FIRST = { "CCCC", " SNN", " NNN", " NNN", " NNN", " NNN" }, BAY = { "CCCC", " #NN", " ##G", " ##G", " ##G", " NNN" }, LAST = { "CCCC", " NNN", " NNN", " NNN", " NNN", " NNN" };

    private IncubatorShape() {}

    /** As {@code [back][up].charAt(side)}. */
    static String[][] slices(int pods) {
        String[][] sides = new String[2 * pods + 2][];
        Arrays.fill(sides, BAY);
        sides[0] = FIRST;
        sides[sides.length - 1] = LAST;
        String[][] slices = new String[FIRST[0].length()][FIRST.length];
        for (int back = 0; back < slices.length; back++) {
            for (int up = 0; up < FIRST.length; up++) {
                StringBuilder row = new StringBuilder();
                for (String[] side : sides) row.append(side[up].charAt(back));
                slices[back][up] = row.toString();
            }
        }
        return slices;
    }
}
