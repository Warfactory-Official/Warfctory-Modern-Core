package com.norwood.wfcore.power.heat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StirlingSimTest {

    @Test
    void coldAirAndHotFireBothHelp() {
        double plain = StirlingSim.efficiency(800, 19, 0.5);
        assertTrue(StirlingSim.efficiency(800, -5, 0.5) > plain);
        assertTrue(StirlingSim.efficiency(1_200, 19, 0.5) > plain);
        assertTrue(StirlingSim.efficiency(800, 70, 0.5) < plain);
        assertEquals(0, StirlingSim.efficiency(19, 19, 0.5));
    }

    @Test
    void hungryEngineCoolsItsHotEnd() {
        assertEquals(800, StirlingSim.hotEnd(800, 20, 30, 30), 1e-9);
        assertEquals(410, StirlingSim.hotEnd(800, 20, 15, 30), 1e-9);
        assertEquals(20, StirlingSim.hotEnd(800, 20, 0, 0), 1e-9);
    }

    @Test
    void pressureCostsHeatLimit() {
        assertEquals(800, StirlingSim.limit(800, 1, 20), 1e-9);
        assertEquals(660, StirlingSim.limit(800, 8, 20), 1e-9);
    }

    @Test
    void anySpeedAboveZeroIsReachedFromRest() {
        double speed = 0;
        for (int tick = 0; tick < 400; tick++) speed = HeatSim.spin(speed, 0.3, 0.02);
        assertEquals(0.3, speed, 1e-3);
        for (int tick = 0; tick < 400; tick++) speed = HeatSim.spin(speed, 0, 0.02);
        assertEquals(0, speed);
    }
}
