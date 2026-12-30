package com.norwood.wfcore.power.climate;

import com.norwood.wfcore.common.machine.TransformerHeat;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClimateMathTest {

    @Test
    void turbineGainsInColdWithinTenPercentOverall() {
        double plains = ClimateMath.turbineOutput(19, 15, 0.004, 0.05);
        double cold = ClimateMath.turbineOutput(-26, 15, 0.004, 0.05);
        double hot = ClimateMath.turbineOutput(55, 15, 0.004, 0.05);
        assertEquals(0.984, plains, 1e-9);
        assertEquals(1.05, cold, 1e-9);
        assertEquals(0.95, hot, 1e-9);
    }

    @Test
    void engineIsUntouchedAboveTheColdLine() {
        assertEquals(1, ClimateMath.engineOutput(19, 5, 0.03), 0);
        assertEquals(0.97, ClimateMath.engineOutput(-5, 5, 0.03), 1e-9);
        assertEquals(0, ClimateMath.coldStartTicks(19, 5, 4));
        assertEquals(40, ClimateMath.coldStartTicks(-5, 5, 4));
    }

    @Test
    void onlyHotAndColdSitesAreBeyondTheLines() {
        assertEquals(0, ClimateMath.beyond(19, 5, 25), 0);
        assertEquals(-10, ClimateMath.beyond(-5, 5, 25), 0);
        assertEquals(30, ClimateMath.beyond(55, 5, 25), 0);
    }

    @Test
    void transformerRatedAtTheReferenceSite() {
        assertEquals(293, ClimateMath.transformerAir(19, 19, 293, 1), 0);
        assertEquals(329, ClimateMath.transformerAir(55, 19, 293, 1), 0);
    }

    @Test
    void hotSiteLeavesLessMarginAtEqualEfficiency() {
        double plains = settle(TransformerHeat.T_AMB), desert = settle(TransformerHeat.T_AMB + 36);
        assertEquals(plains + 36, desert, 0.5);
        assertTrue(desert < TransformerHeat.T_MAX, "T " + desert);
    }

    private static double settle(double air) {
        TransformerHeat heat = new TransformerHeat();
        heat.ambient(air);
        heat.set(air);
        for (int i = 0; i < 20_000; i++) {
            heat.step(TransformerHeat.heatOf(Math.round((1 - heat.eta()) * 32_768)), demand -> 0);
        }
        return heat.temperature();
    }
}
