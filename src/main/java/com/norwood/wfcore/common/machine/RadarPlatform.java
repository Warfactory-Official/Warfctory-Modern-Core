package com.norwood.wfcore.common.machine;

/** Letters: predicates in {@code WFMachines}. */
public final class RadarPlatform {

    /** Front to back, then up, then along the front's clockwise. */
    public static final String[][] SLICES = {
            { "BBBBBBBBB", "         ", "         ", "         ", "DDDDDDDDD", "         ",
                    "         ", "         ", "         ", "         ", "         " },
            { "BBBBBBBBB", " CKKKKKC ", " CKKAKKC ", " CEEEEEC ", "DDDDDDDDD", "         ",
                    "         ", "         ", "         ", "         ", "         " },
            { "BBBBBBBBB", " K     K ", " K     K ", " E     E ", "DDDDDDDDD", "  C   C  ",
                    "  C   C  ", "  CCCCC  ", "  C   C  ", "  C   C  ", "  EEEEE  " },
            { "BBBBBBBBB", " K     K ", " K     K ", " E     E ", "DDDDDDDDD", "         ",
                    "         ", "  C   C  ", "         ", "         ", "  EEEEE  " },
            { "BBBBBBBBB", " K  F  K ", " K  F  K ", " E  F  E ", "DDDDFDDDD", "    F    ",
                    "    F    ", "  C F C  ", "    F    ", "    F    ", "  EEEEE  " },
            { "BBBBBBBBB", " K     K ", " K     K ", " E     E ", "DDDDDDDDD", "         ",
                    "         ", "  C   C  ", "         ", "         ", "  EEEEE  " },
            { "BBBBBBBBB", " K     K ", " K     K ", " E     E ", "DDDDDDDDD", "  C   C  ",
                    "  C   C  ", "  CCCCC  ", "  C   C  ", "  C   C  ", "  EEEEE  " },
            { "BBBBBBBBB", " CKKKKKC ", " CKKKKKC ", " CEEEEEC ", "DDDDDDDDD", "         ",
                    "         ", "         ", "         ", "         ", "         " },
            { "BBBBBBBBB", "         ", "         ", "         ", "DDDDDDDDD", "         ",
                    "         ", "         ", "         ", "         ", "         " },
    };
    /** Place of the controller; layers of the platform. */
    public static final int SLICE = 1, COLUMN = 4, LAYER = 2, LAYERS = 11;

    private RadarPlatform() {}
}
