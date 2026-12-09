package com.norwood.wfcore.common.machine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransformerHeatTest {

    private static final long RATED = 32768;

    private static TransformerHeat run(long load, int ticks, double coolantPerTick) {
        TransformerHeat h = new TransformerHeat();
        for (int i = 0; i < ticks; i++) {
            double qIn = TransformerHeat.heatOf(Math.round((1 - h.eta()) * load));
            double[] left = { coolantPerTick };
            h.step(qIn, demand -> {
                double take = Math.min(demand, left[0]);
                left[0] -= take;
                return take;
            });
        }
        return h;
    }

    @Test
    void lightLoadStaysNearAmbientAtFullEfficiency() {
        TransformerHeat h = run(1000, 5000, 0);
        assertTrue(h.temperature() < TransformerHeat.T_AMB + 2, "T " + h.temperature());
        assertTrue(h.eta() > 0.975, "eta " + h.eta());
    }

    @Test
    void uncooledFullLoadSettlesNear82To85Percent() {
        TransformerHeat h = run(RATED, 20000, 0);
        assertTrue(h.eta() > 0.80 && h.eta() < 0.85, "eta " + h.eta());
        assertTrue(!h.overheated(), "T " + h.temperature());
    }

    @Test
    void overloadRunsAwayPastTmax() {
        TransformerHeat h = run(RATED * 3 / 2, 20000, 0);
        assertTrue(h.overheated(), "T " + h.temperature());
    }

    @Test
    void coolantRestoresEfficiencyUnderFullLoad() {
        TransformerHeat h = run(RATED, 20000, 1e9);
        assertTrue(h.eta() > 0.97, "eta " + h.eta());
        assertEquals(TransformerHeat.T_AMB, h.temperature(), TransformerHeat.COOL_BAND + 1);
    }

    @Test
    void coolantIsNotDrawnAtOrBelowAmbientBand() {
        TransformerHeat h = new TransformerHeat();
        boolean[] drawn = { false };
        for (int i = 0; i < 100; i++) h.step(0.5, d -> {
            drawn[0] = true;
            return d;
        });
        assertTrue(!drawn[0]);
        assertTrue(h.temperature() < TransformerHeat.T_AMB + TransformerHeat.COOL_BAND);
    }

    @Test
    void temperatureNeverDropsBelowAmbient() {
        TransformerHeat h = new TransformerHeat();
        h.set(300);
        h.step(0, d -> 1e9);
        assertEquals(TransformerHeat.T_AMB, h.temperature(), 1e-9);
    }
}
