package com.norwood.wfcore.powerline;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SagTest {

    private static float[] along(float length) {
        return new float[] { 0, 0, 0, length, 0, 0 };
    }

    @Test
    void parabolaIsWeightTimesLengthSquaredOverEightStrength() {
        ACConductor w = ACConductor.ACSR;
        assertEquals(w.weight() * 2500f / (8f * w.strength()), Span.sag(w, along(50)), 1e-5f);
    }

    @Test
    void doublingTheSpanQuadruplesTheSag() {
        for (ACConductor w : ACConductor.VALUES) {
            assertEquals(4f * Span.sag(w, along(30)), Span.sag(w, along(60)), 1e-4f, w.id);
        }
    }

    @Test
    void sagIsUncapped() {
        assertTrue(Span.sag(ACConductor.GALVANIZED_STEEL, along(200)) > 50f);
    }

    @Test
    void sagDependsOnEndToEndDistanceOnly() {
        ACConductor w = ACConductor.AAAC;
        assertEquals(Span.sag(w, along(50)), Span.sag(w, new float[] { 0, 0, 0, 30, 0, 40 }), 1e-4f);
        assertEquals(Span.sag(w, along(50)), Span.sag(w, new float[] { 0, 0, 0, 0, 30, 40 }), 1e-4f);
    }

    @Test
    void strongerTiersHoldLongerSpansAtEqualSag() {
        float last = 0;
        for (ACConductor w : ACConductor.VALUES) {
            float reach = (float) Math.sqrt(8f * w.strength() * 4f / w.weight());
            assertTrue(reach > last, w.id + " reach " + reach);
            last = reach;
        }
    }

    @Test
    void throughputRisesWithTier() {
        long last = 0;
        for (ACConductor w : ACConductor.VALUES) {
            assertTrue(w.throughput > last, w.id);
            last = w.throughput;
        }
    }
}
