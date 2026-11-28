package com.norwood.wfcore.powerline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PylonKindTest {

    private static final float[] LOOKS = { 0, 45, 90, 135, 180, 225, 270, 315, 30, -100 };

    @Test
    void footprintFitsPartBlockOffsets() {
        for (PylonKind kind : PylonKind.VALUES) {
            for (float look : LOOKS) {
                List<BlockPos> cells = kind.footprint(kind.yawFor(look));
                assertEquals(BlockPos.ZERO, cells.get(0), kind + " core first");
                assertEquals(cells.size(), new HashSet<>(cells).size(), kind + " duplicate cells");
                for (BlockPos c : cells) {
                    assertTrue(Math.abs(c.getX()) <= 2 && Math.abs(c.getZ()) <= 2, kind + " dx/dz " + c);
                    assertTrue(c.getY() >= 0 && c.getY() <= 13, kind + " dy " + c);
                }
            }
        }
    }

    @Test
    void portsFaceOutOfTheFootprint() {
        for (PylonKind kind : PylonKind.VALUES) {
            for (float look : LOOKS) {
                int yaw = kind.yawFor(look);
                Set<BlockPos> cells = new HashSet<>(kind.footprint(yaw));
                for (Direction facing : Direction.values()) {
                    for (PylonKind.PortAt p : kind.ports(yaw, facing)) {
                        assertTrue(cells.contains(p.offset()), kind + " port off footprint " + p);
                        assertFalse(cells.contains(p.offset().relative(p.face())), kind + " port faces inward " + p);
                        assertEquals(0, p.offset().getY(), kind + " port above ground " + p);
                    }
                    if (!kind.connector()) break;
                }
            }
        }
        assertEquals(8, PylonKind.SUBSTATION.ports(0, Direction.UP).size());
        assertEquals(0, PylonKind.LARGE.ports(0, Direction.UP).size());
    }

    @Test
    void portsFeedOwnNodes() {
        int all = 0;
        for (PylonKind.PortAt p : PylonKind.SUBSTATION.ports(0, Direction.UP)) {
            assertEquals(1, Integer.bitCount(p.nodes()), "substation port " + p);
            all |= p.nodes();
        }
        assertEquals(0b1111, all);
        assertEquals(0b111, PylonKind.MEDIUM_WOOD_TRANSFORMER.ports(0, Direction.UP).get(0).nodes());
    }

    @Test
    void armRunsAcrossThePlacersLook() {
        for (PylonKind kind : new PylonKind[] { PylonKind.MEDIUM_WOOD, PylonKind.LARGE, PylonKind.SUBSTATION }) {
            for (float look : new float[] { 0, 90, 180, 270 }) {
                Vec3[] m = kind.mounts(BlockPos.ZERO, kind.yawFor(look), Direction.UP);
                Vec3 arm = m[m.length - 1].subtract(m[0]);
                double rad = Math.toRadians(look);
                Vec3 dir = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
                assertEquals(0, new Vec3(arm.x, 0, arm.z).dot(dir), 1e-6, kind + " look " + look);
            }
        }
    }

    @Test
    void connectorMountSitsOffItsFace() {
        Vec3 m = PylonKind.CONNECTOR_SUPER.mounts(BlockPos.ZERO, 0, Direction.EAST)[0];
        assertEquals(new Vec3(0.875, 0.5, 0.5), m);
    }
}
