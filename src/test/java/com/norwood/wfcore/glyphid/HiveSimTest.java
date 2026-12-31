package com.norwood.wfcore.glyphid;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HiveSimTest {

    @Test
    void fullPaceHoldsOnlyWithoutFaults() {
        assertEquals(0.1, HiveSim.temper(1, 0, 0, 0), 1e-9);
        assertTrue(HiveSim.temper(4, 0, 0, 0) < 0.8);
        assertTrue(HiveSim.temper(4, 0, 2, 0) >= 1);
        assertTrue(HiveSim.temper(4, 0, 2, 0.4) < 0.8);
        assertTrue(HiveSim.temper(1, 1, 0, 0) >= 1);
    }

    @Test
    void halfFullHatchesFastest() {
        assertEquals(1, HiveSim.hatching(4, 8, 0.5, 0.1), 1e-9);
        assertEquals(0.1, HiveSim.hatching(8, 8, 0.5, 0.1), 1e-9);
        for (int full = 1; full < 4; full++) assertTrue(HiveSim.hatching(full, 8, 0.5, 0.1) < HiveSim.hatching(full + 1, 8, 0.5, 0.1));
        for (int full = 4; full < 8; full++) assertTrue(HiveSim.hatching(full, 8, 0.5, 0.1) > HiveSim.hatching(full + 1, 8, 0.5, 0.1));
    }

    @Test
    void strainStopsAtItsGoal() {
        assertEquals(0.3, HiveSim.towards(0.25, 0.3, 0.1), 1e-9);
        assertEquals(0.3, HiveSim.towards(0.35, 0.3, 0.1), 1e-9);
    }
}
