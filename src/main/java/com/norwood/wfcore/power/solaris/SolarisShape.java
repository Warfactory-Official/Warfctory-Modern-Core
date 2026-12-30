package com.norwood.wfcore.power.solaris;

/** Layers from the ground up, rows front to back, blocks clockwise seen from the front. */
final class SolarisShape {

    static final int LEAST = 4, MOST = 12, MIDDLE = 3;
    static final String[][] BASE = {
            { " XXXXX ", "XXXXXXX", "XXXXXXX", "XXXXXXX", "XXXXXXX", "XXXXXXX", " XXXXX " },
            { "  PSP  ", "  XXX  ", "PXXXXXP", "PXXXXXP", "PXXXXXP", "  XXX  ", "  PPP  " },
    };
    static final String[] COILS = { "       ", "       ", "  HCH  ", "  C#C  ", "  HCH  ", "       ", "       " };
    private static final String[] CAP = { "       ", "       ", "  HHH  ", "  HHH  ", "  HHH  ", "       ", "       " },
            LIGHT = { "       ", "       ", "  GGG  ", "  G#G  ", "  GGG  ", "       ", "       " };
    /** The last four are replaced by the model. */
    static final String[][] TOP = { CAP, LIGHT, LIGHT, LIGHT, CAP };
    static final int CROWN = 4;

    private SolarisShape() {}

    /** Every layer, in the order {@code ReactorTestRig} builds: {@code [back][up]}. */
    static String[][] slices(int layers) {
        String[][] slices = new String[COILS.length][BASE.length + layers + TOP.length];
        for (int back = 0; back < slices.length; back++) {
            for (int up = 0; up < slices[back].length; up++) {
                int above = up - BASE.length - layers;
                slices[back][up] = (up < BASE.length ? BASE[up] : above < 0 ? COILS : TOP[above])[back];
            }
        }
        return slices;
    }
}
