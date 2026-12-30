package com.norwood.wfcore.power.steam_turbine;

import com.norwood.wfcore.power.turbine.FlowMatch;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SteamTurbineSimTest {

    @Test
    void sizeGrowsWithPowerExponent() {
        assertEquals(1, SteamTurbineSim.size(100, 3), 1e-9);
        assertEquals(8, SteamTurbineSim.size(200, 3), 1e-9);
    }

    @Test
    void everyEfficiencyStepStillPaysAndStaysBelowOne() {
        double last = 0;
        for (int stat : new int[] { 100, 105, 115, 140, 185, 250 }) {
            double now = SteamTurbineSim.efficiency(stat, 0.1);
            assertTrue(now > last && now < 1, stat + " -> " + now);
            last = now;
        }
    }

    @Test
    void matchedFlowBeatsStarvedAndFlooded() {
        assertEquals(100, FlowMatch.effective(100, 100, 0.5, 0), 1e-9);
        assertEquals(25, FlowMatch.effective(50, 100, 0.5, 0), 1e-9);
        assertEquals(75, FlowMatch.effective(150, 100, 0.5, 0), 1e-9);
    }

    @Test
    void tolerantRotorLosesNothingNearItsOptimum() {
        assertEquals(85, FlowMatch.effective(85, 100, 0.5, 0.2), 1e-9);
        assertEquals(115, FlowMatch.effective(115, 100, 0.5, 0.2), 1e-9);
        assertTrue(FlowMatch.effective(60, 100, 0.5, 0.2) > FlowMatch.effective(60, 100, 0.5, 0));
    }

    @Test
    void valveCountsInOptimalFlow() {
        SteamTurbineSim sim = new SteamTurbineSim(2);
        sim.admit(new double[] { 100, 300 }, new int[] { 1_000, 0 }, 1, 1.5);
        assertEquals(100, sim.flow[0]);
        assertEquals(300, sim.flow[1]);
    }
}
