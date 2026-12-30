package com.norwood.wfcore.power.greenhouse;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GrowthSimTest {

    @Test
    void warmthEndsAtBothEnds() {
        assertEquals(0, GrowthSim.warmth(0, 0, 40));
        assertEquals(1, GrowthSim.warmth(10, 0, 40));
        assertEquals(1, GrowthSim.warmth(40, 0, 40));
        assertEquals(0, GrowthSim.warmth(60, 0, 40));
        assertEquals(0, GrowthSim.heating(10, 0, 6));
        assertEquals(120, GrowthSim.heating(-10, 0, 6));
    }

    @Test
    void monocultureWearsAndRotationRestores() {
        double soil = 1;
        for (int i = 0; i < 10; i++) soil = GrowthSim.after(soil, true, 0.15, 0.3);
        assertEquals(0, soil);
        assertEquals(1 / 3.0, GrowthSim.soil(soil), 1e-9);
        for (int i = 0; i < 4; i++) soil = GrowthSim.after(soil, false, 0.15, 0.3);
        assertEquals(1, soil);
    }

    @Test
    void loopCloses() {
        assertEquals(TrayLoop.at(0).y(), TrayLoop.at(0.999999).y(), 1e-2);
        assertEquals(TrayLoop.at(0).x(), TrayLoop.at(0.999999).x(), 1e-2);
    }
}
