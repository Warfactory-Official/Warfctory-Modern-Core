package com.norwood.wfcore.power.storage;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class WearTest {

    private static double stress(double level) {
        return Wear.stress(level, 0.25, 4, 3);
    }

    @Test
    void stressIsLowNearFullAndSteepNearEmpty() {
        assertEquals(0.25, stress(1), 1e-12);
        assertEquals(4, stress(0), 1e-12);
        assertTrue(stress(0.9) - stress(1) < 0.01);
        assertTrue(stress(0) - stress(0.1) > 0.9);
        for (int i = 0; i < 100; i++) assertTrue(stress(i / 100.0) > stress((i + 1) / 100.0));
    }

    @Test
    void aDeepDischargeWearsMoreThanShallowOnesOfTheSameEnergy() {
        double deep = integral(0, 1);
        double shallow = 2 * integral(0.5, 1);
        assertTrue(deep > 2 * shallow, deep + " vs " + shallow);
        assertEquals(0.25 + 3.75 / 4, deep, 1e-3);
    }

    private static double integral(double from, double to) {
        double sum = 0, step = (to - from) / 10_000;
        for (int i = 0; i < 10_000; i++) sum += stress(from + (i + 0.5) * step) * step;
        return sum;
    }

    @Test
    void wearLowersCapacityToTheFloorThenKills() {
        assertEquals(1000, Wear.usable(1000, 0, 0, 0.6, 0.3));
        assertEquals(800, Wear.usable(1000, 0.5, 0, 0.6, 0.3));
        assertEquals(600, Wear.usable(1000, 0.999999, 0, 0.6, 0.3), 1);
        assertEquals(0, Wear.usable(1000, 1, 0, 0.6, 0.3));
        assertEquals(700, Wear.usable(1000, 0, 1, 0.6, 0.3), 1);
        assertEquals(490, Wear.usable(1000, 0, 2, 0.6, 0.3), 1);
    }

    @Test
    void lifeCountsStressWeightedFullDischarges() {
        assertEquals(1, Wear.added(500 * 1000, 1, 1000, 500), 1e-12);
        assertEquals(3 * Wear.added(1000, 0.5, 1000, 500), Wear.added(1000, 1.5, 1000, 500), 1e-12);
    }

    @Test
    void climateIsNeutralInTheMiddle() {
        assertEquals(1, Wear.cold(19, 10, 0.005, 0.75));
        assertEquals(0.925, Wear.cold(-5, 10, 0.005, 0.75), 1e-12);
        assertEquals(0.75, Wear.cold(-200, 10, 0.005, 0.75));
        assertEquals(1, Wear.heat(19, 30, 0.02));
        assertEquals(1.5, Wear.heat(55, 30, 0.02), 1e-12);
    }

    @Test
    void aSplitLosesNothing() {
        Random random = new Random(1);
        for (int round = 0; round < 2000; round++) {
            long[] room = new long[1 + random.nextInt(16)];
            for (int i = 0; i < room.length; i++) room[i] = random.nextBoolean() ? random.nextLong(1L << 40) : 0;
            long total = Arrays.stream(room).sum();
            long amount = total == 0 ? 0 : random.nextLong(total + 1);
            long[] share = Wear.split(amount, room);
            assertEquals(amount, Arrays.stream(share).sum());
            for (int i = 0; i < room.length; i++) assertTrue(share[i] >= 0 && share[i] <= room[i]);
        }
    }

    @Test
    void chargingLosesTheRoundTripShare() {
        assertEquals(100, Wear.taken(85, 0.15));
        assertEquals(85, Wear.taken(85, 0));
    }

    @Test
    void anHourLeaksTheSetShareOfTheStoredEnergy() {
        double stored = 1_000_000;
        double left = stored;
        for (int second = 0; second < 3600; second++) left -= Wear.leak(left, 0.05, 20);
        assertEquals(950_000, left, 0.01);
    }
}
