package com.norwood.wfcore.common.machine;

import net.minecraft.util.Mth;

/** Where along the bed a vehicle is built. */
final class BedShift {

    private BedShift() {}

    /**
     * Fewest whole blocks to within both limits; longer than the bed => ends stick out alike.
     *
     * @param least puts one end on the bed's edge, {@code most} the other
     */
    static int shift(double least, double most) {
        if (least > most) {
            return Mth.floor((least + most) / 2 + 0.5);
        }
        return least > 0 ? Mth.ceil(least) : most < 0 ? Mth.floor(most) : 0;
    }
}
