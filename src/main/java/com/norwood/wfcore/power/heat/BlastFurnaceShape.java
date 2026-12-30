package com.norwood.wfcore.power.heat;

/**
 * One to three stacks in a row, five blocks apart as the widest beds are. 'S' controller, 'B' brick, 'C' brick or hatch, 'A' air.
 * Sides run clockwise from the front: stack 0 lies counterclockwise of the controller.
 */
final class BlastFurnaceShape {

    static final int STACKS = 3, MIDDLE = 1, APART = 5;
    /** Side stacks as bits. */
    static final int NONE = 0, BOTH = 3;
    private static final int WIDTH = 13, DEEP = 3;

    private BlastFurnaceShape() {}

    /** Blocks from the bed to the chimney's mouth. */
    static int height(int stack) {
        return stack == MIDDLE ? 7 : 5;
    }

    /** Lower edge of the chimney. */
    static int shoulder(int stack) {
        return stack == MIDDLE ? 4 : 3;
    }

    /** Bit of a side stack. */
    static int bit(int stack) {
        return stack == 0 ? 1 : 2;
    }

    static boolean has(int sides, int stack) {
        return stack == MIDDLE || (sides & bit(stack)) != 0;
    }

    static String[][] slices(int sides) {
        int from = has(sides, 0) ? 0 : APART, to = has(sides, 2) ? WIDTH : WIDTH - APART;
        String[][] slices = new String[DEEP][height(MIDDLE)];
        for (int back = 0; back < DEEP; back++) {
            for (int up = 0; up < slices[back].length; up++) {
                StringBuilder row = new StringBuilder();
                for (int side = from; side < to; side++) row.append(at(side, up, back));
                slices[back][up] = row.toString();
            }
        }
        return slices;
    }

    /** With the bridge that ties a side stack to the middle one. */
    static char at(int side, int up, int back) {
        int stack = side / APART, x = side % APART;
        if (x >= DEEP) return back == 1 && up < 2 ? 'B' : ' ';
        if (up >= height(stack)) return ' ';
        if (x == 1 && back == 1) return up == 0 ? 'B' : 'A';
        if (up >= shoulder(stack)) return x != 1 && back != 1 ? ' ' : 'B';
        if (x == 1 && back == 0 && up < 2) return up == 1 ? 'B' : stack == MIDDLE ? 'S' : 'C';
        return up < 3 ? 'C' : 'B';
    }

    /** First column of a side stack and its bridge, {@link #APART} columns wide. */
    static int first(int stack) {
        return stack == 0 ? 0 : WIDTH - APART;
    }
}
