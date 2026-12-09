package com.norwood.wfcore.powerline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * NTM pylon set. Model space: origin = core block bottom centre, arm/mount row along +Z, rotated by yaw
 * (+Z -> (sin yaw, cos yaw)). Connectors: origin = attached face centre, +Y = facing.
 * Node = mount, each its own circuit (!= NTM: pylon = one node); joined only by a shared port.
 */
public enum PylonKind {

    CONNECTOR("connector", "red_connector", Shape.CONNECTOR, column(0), Port.BACK, mounts(0, 0.5, 0)),
    CONNECTOR_SUPER("connector_super", "red_connector", Shape.CONNECTOR, column(0), Port.BACK, mounts(0, 0.875, 0)),
    PYLON_WOOD("pylon_wood", "red_pylon", Shape.POST, column(4), Port.SIDES, mounts(0, 5.5, 0)),
    PYLON_STEEL("pylon_steel", "red_pylon", Shape.POST, column(4), Port.SIDES, mounts(0, 5.5, 0)),
    MEDIUM_WOOD("pylon_medium_wood", "red_pylon", Shape.POST, column(6), Port.NONE, medium()),
    MEDIUM_WOOD_TRANSFORMER("pylon_medium_wood_transformer", "red_pylon", Shape.POST, column(6), Port.REAR, medium()),
    MEDIUM_STEEL("pylon_medium_steel", "red_pylon", Shape.POST, column(6), Port.NONE, medium()),
    MEDIUM_STEEL_TRANSFORMER("pylon_medium_steel_transformer", "red_pylon", Shape.POST, column(6), Port.REAR, medium()),
    LARGE("pylon_large", "red_pylon_large", Shape.FULL, box(1, 13, 1), Port.NONE, large()),
    SUBSTATION("substation", "substation", Shape.FULL, box(1, 4, 2), Port.CORNERS, substation());

    public static final PylonKind[] VALUES = values();
    public static final double SHIELD_RISE = 1.5;

    public final String id;
    public final String icon;
    public final Shape shape;
    final int[][] cells;
    final Port port;
    final Vec3[] mounts;

    PylonKind(String id, String icon, Shape shape, int[][] cells, Port port, Vec3[] mounts) {
        this.id = id;
        this.icon = icon;
        this.shape = shape;
        this.cells = cells;
        this.port = port;
        this.mounts = mounts;
    }

    public int nodes() {
        return mounts.length;
    }

    /** Highest mount above the core base. */
    public double height() {
        double h = 0;
        for (Vec3 m : mounts) h = Math.max(h, m.y);
        return h;
    }

    private int allNodes() {
        return (1 << mounts.length) - 1;
    }

    public boolean connector() {
        return shape == Shape.CONNECTOR;
    }

    public boolean grounded() {
        return port != Port.NONE;
    }

    /** Footprint offsets from the core, core first; yaw snapped to 90 degrees. */
    public List<BlockPos> footprint(int yaw) {
        List<BlockPos> out = new ArrayList<>(cells.length);
        for (int[] c : cells) out.add(rotateCell(c[0], c[1], c[2], yaw));
        return out;
    }

    public Vec3[] mounts(BlockPos core, int yaw, Direction facing) {
        Vec3[] out = new Vec3[mounts.length];
        for (int i = 0; i < mounts.length; i++) out[i] = place(mounts[i], core, yaw, facing);
        return out;
    }

    /** Shield wire attachment: on the pole axis, {@link #SHIELD_RISE} above the highest mount. */
    public Vec3 shieldMount(BlockPos core, int yaw, Direction facing) {
        return place(new Vec3(0, height() + SHIELD_RISE, 0), core, yaw, facing);
    }

    private Vec3 place(Vec3 m, BlockPos core, int yaw, Direction facing) {
        if (connector()) {
            return Vec3.atCenterOf(core).add(Vec3.atLowerCornerOf(facing.getNormal()).scale(m.y - 0.5));
        }
        double rad = Math.toRadians(yaw * 45.0);
        double s = Math.sin(rad), c = Math.cos(rad);
        return new Vec3(core.getX() + 0.5 + m.x * c + m.z * s, core.getY() + m.y, core.getZ() + 0.5 - m.x * s + m.z * c);
    }

    public List<PortAt> ports(int yaw, Direction facing) {
        List<PortAt> out = new ArrayList<>();
        switch (port) {
            case NONE -> {}
            case BACK -> out.add(new PortAt(BlockPos.ZERO, facing.getOpposite(), allNodes()));
            case SIDES -> {
                for (Direction d : Direction.Plane.HORIZONTAL) out.add(new PortAt(BlockPos.ZERO, d, allNodes()));
            }
            case REAR -> out.add(new PortAt(BlockPos.ZERO, rotate(Direction.NORTH, yaw), allNodes()));
            case CORNERS -> {
                for (int x = -1; x <= 1; x += 2) {
                    for (int z = -2; z <= 2; z += 4) {
                        BlockPos cell = rotateCell(x, 0, z, yaw);
                        int node = 1 << ((z > 0 ? 0 : 2) + (x > 0 ? 0 : 1));
                        out.add(new PortAt(cell, rotate(x > 0 ? Direction.EAST : Direction.WEST, yaw), node));
                        out.add(new PortAt(cell, rotate(z > 0 ? Direction.SOUTH : Direction.NORTH, yaw), node));
                    }
                }
            }
        }
        return out;
    }

    /** Yaw (x45 degrees) for a placer looking along {@code yRot}; arm perpendicular to the look. */
    public int yawFor(float yRot) {
        int y = Math.floorMod(Math.round((90.0f - yRot) / 45.0f), 8);
        return switch (shape) {
            case CONNECTOR -> 0;
            case POST -> mounts.length == 1 ? 0 : y & ~1;
            case FULL -> this == SUBSTATION ? y & 2 : y & 3;
        };
    }

    private static BlockPos rotateCell(int x, int y, int z, int yaw) {
        return switch ((yaw / 2) & 3) {
            case 1 -> new BlockPos(z, y, -x);
            case 2 -> new BlockPos(-x, y, -z);
            case 3 -> new BlockPos(-z, y, x);
            default -> new BlockPos(x, y, z);
        };
    }

    private static Direction rotate(Direction d, int yaw) {
        for (int i = (yaw / 2) & 3; i > 0; i--) d = d.getCounterClockWise();
        return d;
    }

    private static int[][] column(int up) {
        int[][] c = new int[up + 1][];
        for (int y = 0; y <= up; y++) c[y] = new int[] { 0, y, 0 };
        return c;
    }

    private static int[][] box(int rx, int up, int rz) {
        List<int[]> c = new ArrayList<>();
        c.add(new int[] { 0, 0, 0 });
        for (int y = 0; y <= up; y++) {
            for (int x = -rx; x <= rx; x++) {
                for (int z = -rz; z <= rz; z++) {
                    if (x != 0 || y != 0 || z != 0) c.add(new int[] { x, y, z });
                }
            }
        }
        return c.toArray(int[][]::new);
    }

    private static Vec3[] mounts(double x, double y, double z) {
        return new Vec3[] { new Vec3(x, y, z) };
    }

    private static Vec3[] medium() {
        return new Vec3[] { new Vec3(0, 7.5, 0), new Vec3(0, 7.5, 1), new Vec3(0, 7.5, 2) };
    }

    private static Vec3[] large() {
        double top = 0.8125, side = 3.375;
        return new Vec3[] { new Vec3(0, 11.5 + top, side), new Vec3(0, 11.5 - top, side),
                new Vec3(0, 11.5 + top, -side), new Vec3(0, 11.5 - top, -side) };
    }

    private static Vec3[] substation() {
        return new Vec3[] { new Vec3(0, 5.25, 0.5), new Vec3(0, 5.25, 1.5), new Vec3(0, 5.25, -0.5),
                new Vec3(0, 5.25, -1.5) };
    }

    /** {@code nodes}: bitmask of fed nodes. */
    public record PortAt(BlockPos offset, Direction face, int nodes) {}

    public enum Shape { CONNECTOR, POST, FULL }

    enum Port { NONE, BACK, SIDES, REAR, CORNERS }
}
