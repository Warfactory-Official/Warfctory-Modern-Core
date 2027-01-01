package com.norwood.wfcore.client.render.assembly;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuildClockTest {

    private static final int STEP = 10, TICKS = 300;

    @Test
    void runsSmoothlyBetweenSyncs() {
        BuildClock clock = new BuildClock(STEP);
        float last = 0;
        for (int t = 0; t < TICKS; t++) {
            assertTrue(clock.tick(t / STEP * STEP, TICKS, true));
            float at = clock.at(1) * TICKS;
            assertTrue(at >= last && at - last < 2.5F, last + " -> " + at + " at " + t);
            assertEquals(t, at, STEP, "off the machine");
            last = at;
        }
    }

    @Test
    void holdsTheFinishedBuildThenStartsTheNext() {
        BuildClock clock = new BuildClock(STEP);
        for (int t = 0; t < TICKS; t++) {
            clock.tick(t / STEP * STEP, TICKS, true);
        }
        for (int t = 0; t < BuildClock.HOLD; t++) {
            assertTrue(clock.tick(t / STEP * STEP, TICKS, true));
            assertEquals(1, clock.at(1), 1e-6F);
        }
        assertTrue(clock.tick(BuildClock.HOLD, TICKS, true));
        assertEquals(BuildClock.HOLD, clock.at(1) * TICKS, 2);
    }

    @Test
    void endsAfterTheLastBuild() {
        BuildClock clock = new BuildClock(STEP);
        for (int t = 0; t < TICKS; t++) {
            clock.tick(t / STEP * STEP, TICKS, true);
        }
        int held = 0;
        while (clock.tick(0, 0, false)) {
            assertTrue(held++ <= BuildClock.HOLD);
        }
        assertEquals(BuildClock.HOLD, held);
    }

    @Test
    void stallsWithTheMachine() {
        BuildClock clock = new BuildClock(STEP);
        clock.tick(100, TICKS, true);
        for (int t = 0; t < 100; t++) {
            clock.tick(100, TICKS, false);
        }
        assertEquals(100, clock.at(1) * TICKS, 1.5F);
        assertFalse(new BuildClock(STEP).tick(0, 0, false));
    }
}
