package com.norwood.wfcore.power.solaris;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SunTest {

    @Test
    void shinesFromSunriseToSunset() {
        assertEquals(1, Sun.height(0));
        assertEquals(1, Sun.height((float) Math.toRadians(59)), 1e-6);
        assertTrue(Sun.height((float) Math.toRadians(80)) > 0 && Sun.height((float) Math.toRadians(80)) < 0.5);
        assertEquals(0, Sun.height((float) Math.PI));
        assertTrue(Sun.direction((float) Math.toRadians(300)).x > 0, "rises in the east");
    }

    @Test
    void mirrorsAddRecipesUpToTheMost() {
        assertEquals(1, Sun.runs(0, 4, 9));
        assertEquals(9, Sun.runs(32, 4, 9));
        assertEquals(9, Sun.runs(64, 4, 9));
    }

    @Test
    void onlyExcessLightBurnsMetal() {
        assertEquals(4, Sun.limit(4, 1_800, 1_800));
        assertEquals(0, Sun.loss(4, 4, 0.4));
        assertEquals(0.2, Sun.loss(5, 4, 0.4), 1e-9);
        assertEquals(0.4, Sun.loss(40, 4, 0.4), 1e-9);
    }
}
