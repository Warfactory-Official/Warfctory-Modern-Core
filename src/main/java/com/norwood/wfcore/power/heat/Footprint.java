package com.norwood.wfcore.power.heat;

final class Footprint {

    interface Cells {

        char at(int side, int up, int back);
    }

    private Footprint() {}

    static String[][] slices(int width, int height, Cells cells) {
        String[][] slices = new String[width][height];
        for (int back = 0; back < width; back++) {
            for (int up = 0; up < height; up++) {
                StringBuilder row = new StringBuilder();
                for (int side = 0; side < width; side++) {
                    row.append(cells.at(side, up, back));
                }
                slices[back][up] = row.toString();
            }
        }
        return slices;
    }

    static boolean corner(int width, int side, int back) {
        return side % (width - 1) == 0 && back % (width - 1) == 0;
    }

    static boolean inside(int width, int side, int back) {
        return side % (width - 1) != 0 && back % (width - 1) != 0;
    }
}
