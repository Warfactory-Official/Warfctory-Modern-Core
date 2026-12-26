package com.norwood.wfcore.common.machine;

import org.junit.jupiter.api.Test;

import static com.norwood.wfcore.common.machine.BedShift.shift;
import static org.junit.jupiter.api.Assertions.assertEquals;

class VehicleFactoryShiftTest {

    /** Bed 13 long. */
    private static int on(double rear, double front) {
        return shift(-6.5 - rear, 6.5 - front);
    }

    @Test
    void staysWhereItFits() {
        assertEquals(0, on(-3.83, 5.80));
        assertEquals(0, on(-6.5, 6.5));
    }

    @Test
    void movesByTheOverhang() {
        assertEquals(4, on(-10.01, 0.95));
        assertEquals(-4, on(-0.95, 10.01));
        assertEquals(-1, on(-4.22, 7.35));
    }

    @Test
    void longerThanTheBedSticksOutAlike() {
        assertEquals(0, on(-8, 8));
        assertEquals(-3, on(-4, 10));
    }
}
