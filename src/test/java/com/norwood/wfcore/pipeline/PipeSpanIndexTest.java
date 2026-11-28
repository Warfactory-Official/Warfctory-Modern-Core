package com.norwood.wfcore.pipeline;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipeSpanIndexTest {

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    @Test
    void segmentDistanceCases() {
        assertEquals(0, PipeSpanIndex.segmentDistance(v(0, 0, 0), v(10, 0, 0), v(5, 0, -5), v(5, 0, 5)), 1e-9);
        assertEquals(3, PipeSpanIndex.segmentDistance(v(0, 0, 0), v(10, 0, 0), v(5, 3, -5), v(5, 3, 5)), 1e-9);
        assertEquals(2, PipeSpanIndex.segmentDistance(v(0, 0, 0), v(10, 0, 0), v(0, 2, 0), v(10, 2, 0)), 1e-9);
        assertEquals(5, PipeSpanIndex.segmentDistance(v(0, 0, 0), v(10, 0, 0), v(15, 0, 0), v(20, 0, 0)), 1e-9);
        assertEquals(Math.sqrt(2), PipeSpanIndex.segmentDistance(v(0, 0, 0), v(1, 0, 0), v(2, 1, 0), v(2, 1, 0)), 1e-9);
    }

    @Test
    void thickSegmentHitsBoxWithinRadius() {
        AABB block = new AABB(5, 0, 0, 6, 1, 1);
        assertTrue(PipeSpanIndex.hits(v(0, 0.5, 0.5), v(10, 0.5, 0.5), 0.25f, block));
        assertTrue(PipeSpanIndex.hits(v(0, 1.2, 0.5), v(10, 1.2, 0.5), 0.25f, block));
        assertFalse(PipeSpanIndex.hits(v(0, 1.3, 0.5), v(10, 1.3, 0.5), 0.25f, block));
        assertFalse(PipeSpanIndex.hits(v(0, 0.5, 0.5), v(4.7, 0.5, 0.5), 0.25f, block));
    }
}
