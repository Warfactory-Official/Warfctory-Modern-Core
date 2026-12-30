package com.norwood.wfcore.power.heat.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StirlingLinkageTest {

    @Test
    void rodsKeepTheirLengthOverAWholeTurn() {
        for (int step = 0; step < 64; step++) {
            StirlingLinkage at = StirlingLinkage.at((float) (step * Math.PI / 32));
            assertEquals(0.85, Math.hypot(at.crossX() - at.pinX(), StirlingLinkage.WHEEL_Y - at.pinY()), 1e-3);
            double topX = at.pinX() + 0.92 * Math.cos(at.beamRod()), topY = at.pinY() + 0.92 * Math.sin(at.beamRod());
            assertEquals(StirlingLinkage.PIVOT_X + 0.7 * Math.cos(at.beam()) - 0.08 * Math.sin(at.beam()), topX, 2e-3);
            assertEquals(StirlingLinkage.PIVOT_Y + 0.7 * Math.sin(at.beam()) + 0.08 * Math.cos(at.beam()), topY, 2e-3);
            double tailX = StirlingLinkage.PISTON_X + 0.3 * Math.cos(at.link()), tailY = at.pistonY() + 0.3 * Math.sin(at.link());
            assertEquals(StirlingLinkage.PIVOT_X - 0.7 * Math.cos(at.beam()) - 0.08 * Math.sin(at.beam()), tailX, 2e-3);
            assertEquals(StirlingLinkage.PIVOT_Y - 0.7 * Math.sin(at.beam()) + 0.08 * Math.cos(at.beam()), tailY, 2e-3);
        }
    }
}
