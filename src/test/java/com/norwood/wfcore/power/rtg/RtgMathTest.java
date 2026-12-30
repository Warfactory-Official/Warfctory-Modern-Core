package com.norwood.wfcore.power.rtg;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RtgMathTest {

    @Test
    void powerFallsInAStraightLineAndThenStops() {
        assertEquals(1, RtgMath.share(0, 1_000, 0.9), 1e-9);
        assertEquals(0.95, RtgMath.share(500, 1_000, 0.9), 1e-9);
        assertEquals(0, RtgMath.share(1_000, 1_000, 0.9), 1e-9);
    }

    @Test
    void aHatchGivesAtMostOneAmp() {
        assertEquals(96, RtgMath.output(3 * 32, 128));
        assertEquals(128, RtgMath.output(4 * 64, 128));
    }

    @Test
    void fullPlutoniumStillRunsATierRecipeAtTheEndOfItsLife() {
        long life = 14 * RtgMath.TICKS_PER_DAY;
        double share = RtgMath.share(life - 1, life, 0.94);
        assertEquals(120, RtgMath.output(4 * 32 * share, 128));
        assertEquals(481, RtgMath.output(16 * 32 * share, 512));
    }
}
