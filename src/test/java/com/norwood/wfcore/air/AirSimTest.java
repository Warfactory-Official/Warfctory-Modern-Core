package com.norwood.wfcore.air;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AirSimTest {

    @Test
    void filtersChokeLate() {
        assertEquals(1, AirSim.open(0, 0.3), 1e-9);
        assertEquals(0.3, AirSim.open(1, 0.3), 1e-9);
        assertTrue(AirSim.open(0.5, 0.3) > 0.8);
    }

    @Test
    void purityCostsYield() {
        double[] taken = new double[4];
        for (int cut = 1; cut <= 4; cut++) taken[cut - 1] = AirSim.taken(cut, 4, 0.25);
        assertArrayEquals(new double[] { 1, 0.75, 0.5, 0.25 }, taken, 1e-9);
    }

    @Test
    void airThinsUpwardOnly() {
        assertEquals(1, AirSim.density(-60, 500, 0.5), 1e-9);
        assertTrue(AirSim.density(200, 500, 0.5) < AirSim.density(100, 500, 0.5));
        assertEquals(0.5, AirSim.density(5000, 500, 0.5), 1e-9);
    }

    @Test
    void smokeHasALimit() {
        assertEquals(1.75, AirSim.dust(1, 1, 0.75, 6), 1e-9);
        assertEquals(6, AirSim.dust(2.5, 50, 0.75, 6), 1e-9);
    }

    @Test
    void climateHasALimit() {
        assertEquals(1, AirSim.climate(20, 0.005, 0.15), 1e-9);
        assertEquals(0.85, AirSim.climate(-80, 0.005, 0.15), 1e-9);
        assertEquals(1.15, AirSim.climate(200, 0.005, 0.15), 1e-9);
    }
}
