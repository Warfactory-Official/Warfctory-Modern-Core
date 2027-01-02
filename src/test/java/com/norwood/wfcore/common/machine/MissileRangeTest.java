package com.norwood.wfcore.common.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;

import org.junit.jupiter.api.Test;

class MissileRangeTest {

    /** The HE missile. */
    private static final int FUEL = 8000;
    private static final double SPEED = 1.3;
    private static final double CRUISE_Y = 300;
    private static final Vec3 MUZZLE = new Vec3(0, 84, 0);

    private static double missing(double away, Vec3 approach) {
        return MissileRange.missing(FUEL, SPEED, CRUISE_Y, MUZZLE, MUZZLE.add(away, 0, 0), approach, 1500);
    }

    @Test
    void theClimbCostsRange() {
        double range = MissileRange.of(FUEL, SPEED, CRUISE_Y, MUZZLE);
        assertTrue(range < FUEL * SPEED && range > FUEL * SPEED * 0.9, "" + range);
        assertEquals(0, MissileRange.of(10, SPEED, CRUISE_Y, MUZZLE), "dry before it is up");
    }

    @Test
    void theCircleIsWhereTheWarningStarts() {
        double range = MissileRange.of(FUEL, SPEED, CRUISE_Y, MUZZLE);
        assertEquals(0, missing(range - 2, null));
        assertEquals(1000, missing(range + 1000, null), 2);
    }

    @Test
    void comingInFromBehindIsLonger() {
        double range = MissileRange.of(FUEL, SPEED, CRUISE_Y, MUZZLE);
        assertEquals(0, missing(range - 100, null));
        assertTrue(missing(range - 100, new Vec3(1, 0, 0)) > 0, "the detour is free");
    }
}
