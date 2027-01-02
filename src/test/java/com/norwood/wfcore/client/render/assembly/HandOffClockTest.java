package com.norwood.wfcore.client.render.assembly;

import com.norwood.wfcore.common.machine.MissileFactoryMachine;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HandOffClockTest {

    private static final int PROGRESS_STEP = MissileFactoryMachine.PROGRESS_STEP, HAND_OFF = MissileFactoryMachine.HAND_OFF;

    private final HandOffClock clock = new HandOffClock(PROGRESS_STEP, HAND_OFF);
    private Object message = new Object();
    private int sent = -1;
    private boolean sentBack;

    /** As MissileFactoryMachine.tell: a message when the time in it changes. */
    private void hear(int time, boolean back) {
        int now = time < 0 || sent < 0 || back != sentBack || time % PROGRESS_STEP == 0 ? time : sent;
        if (now != sent || back != sentBack) {
            message = new Object();
        }
        sent = now;
        sentBack = back;
        clock.tick(message, now, back);
    }

    private static Vector3f magnet(float at) {
        return MissileHoist.at(at, new Vector3f(9.5F, 3.4F, 15.5F), new Vector3f(4.5F, 3.9F, 11.25F)).magnet();
    }

    /** @param late ticks without a message, the client going on, in the middle */
    @ParameterizedTest
    @ValueSource(ints = {0, 7, 40})
    void theCraneNeverJumps(int late) {
        float last = 0, most = 0;
        for (int t = 0; t < HAND_OFF + 120; t++) {
            int time = t < 110 ? t : Math.max(110, t - late);
            hear(time > HAND_OFF ? -1 : time, false);
            float at = clock.running() ? clock.at(1) : t < 50 ? 0 : HAND_OFF;
            if (t > 0) {
                assertEquals(last, clock.running() ? clock.at(0) : last, 1e-4F, "a jump between ticks");
                assertTrue(at >= last - 1 && at - last <= 2, last + " -> " + at + " at " + t);
                most = Math.max(most, magnet(at).distance(magnet(last)));
            }
            if (late == 0 && t <= HAND_OFF) {
                assertEquals(t, at, 1, "off the factory");
            }
            last = at;
        }
        System.out.printf("CRANE late %d: %.2f blocks in a tick at most%n", late, most);
        assertTrue(most < 1.3F, "moved " + most);
        assertFalse(clock.running(), "never home");
    }

    @Test
    void turnsRoundWithTheFactory() {
        float last = 0;
        for (int t = 0; t <= 240; t++) {
            int time = t <= 115 ? t : 230 - t;
            hear(Math.max(-1, time), t > 115);
            if (clock.running()) {
                assertTrue(Math.abs(clock.at(1) - last) <= 2, last + " -> " + clock.at(1) + " at " + t);
                assertEquals(time, clock.at(1), 3, "off the factory at " + t);
                last = clock.at(1);
            }
        }
        assertEquals(0, last, 2, "not put back");
        assertFalse(clock.running(), "never home");
    }

    @Test
    void joinsHalfWayAndStartsAgain() {
        clock.tick(message, 150, false);
        assertEquals(150, clock.at(0), "seen from the start");
        clock.tick(new Object(), -1, false);
        clock.tick(new Object(), 0, false);
        assertEquals(0, clock.at(0), "the next one begins in the last");
    }

    /** A clock seen for the first time once counted up from the smallest long: the game froze. */
    @Test
    void neverCatchesUpForLong() {
        for (long now : new long[]{0, 1, 24000, Long.MAX_VALUE}) {
            assertEquals(-1, HandOffClock.due(HandOffClock.NEVER, now, 40));
        }
        assertEquals(0, HandOffClock.due(100, 100, 40));
        assertEquals(3, HandOffClock.due(100, 103, 40));
        assertEquals(-1, HandOffClock.due(100, 141, 40));
        assertEquals(-1, HandOffClock.due(100, 99, 40));
    }
}
