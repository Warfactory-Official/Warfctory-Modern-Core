package com.norwood.wfcore.reactor.crane;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

/**
 * Two runways of one height, both along {@code along}, at {@code low} and {@code high} on the other axis, whole from
 * {@code from} to {@code to}.
 */
public record Gantry(Direction.Axis along, int y, int low, int high, int from, int to) {

    static final int MAX_SIDE = 32, MAX_LENGTH = 64, MAX_UP = 28, MIN_UP = 4;
    /** Half a truck; from a runway's middle to the middle of a trolley against the end of the bridge. */
    private static final double TRUCK = 2, TROLLEY = 2.75;
    private static final int MIN_LENGTH = 5;
    /** Blocks. */
    public static final int ROD = 4;

    /** Why there is none, or the gantry. */
    record Search(@Nullable Gantry found, String fault) {}

    /** The lowest pair of runways with {@code base} between them. */
    static Search find(Level level, BlockPos base) {
        String fault = "no_runway";
        for (int up = MIN_UP; up <= MAX_UP; up++) {
            for (Direction.Axis along : new Direction.Axis[] { Direction.Axis.X, Direction.Axis.Z }) {
                BlockPos at = base.above(up);
                Direction side = along == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
                BlockPos high = nearest(level, at, side, along), low = nearest(level, at, side.getOpposite(), along);
                if (high == null || low == null) continue;
                Gantry gantry = grown(level, along, low, high);
                fault = gantry.fault(level);
                if (fault.isEmpty()) return new Search(gantry, "");
            }
        }
        return new Search(null, fault);
    }

    /** The same runways as they are now. */
    Search again(Level level, BlockPos base) {
        int middle = base.get(along);
        BlockPos first = block(low, middle), second = block(high, middle);
        if (!runway(level, first, along) || !runway(level, second, along)) return find(level, base);
        Gantry gantry = grown(level, along, first, second);
        String fault = gantry.fault(level);
        return fault.isEmpty() ? new Search(gantry, "") : new Search(null, fault);
    }

    @Nullable
    private static BlockPos nearest(Level level, BlockPos from, Direction side, Direction.Axis along) {
        for (int i = 1; i <= MAX_SIDE; i++) {
            BlockPos at = from.relative(side, i);
            if (!level.isLoaded(at)) return null;
            if (runway(level, at, along)) return at;
        }
        return null;
    }

    private static boolean runway(Level level, BlockPos at, Direction.Axis along) {
        if (!level.isLoaded(at)) return false;
        BlockState state = level.getBlockState(at);
        return state.is(CraneContent.RUNWAY.get()) && state.getValue(RunwayBlock.AXIS) == along;
    }

    private static Gantry grown(Level level, Direction.Axis along, BlockPos low, BlockPos high) {
        Direction.Axis across = across(along);
        int from = Math.max(end(level, low, along, -1), end(level, high, along, -1));
        int to = Math.min(end(level, low, along, 1), end(level, high, along, 1));
        return new Gantry(along, low.getY(), low.get(across), high.get(across), from, to);
    }

    private static int end(Level level, BlockPos at, Direction.Axis along, int step) {
        Direction way = Direction.fromAxisAndDirection(along, step > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
        for (int i = 0; i < MAX_LENGTH && runway(level, at.relative(way), along); i++) at = at.relative(way);
        return at.get(along);
    }

    private String fault(Level level) {
        if (to - from + 1 < MIN_LENGTH || trolleyTo() < trolleyFrom()) return "too_small";
        for (int side : new int[] { low, high }) {
            for (int end : new int[] { from, to }) {
                if (level.isEmptyBlock(block(side, end).below())) return "no_legs";
            }
        }
        return "";
    }

    private static Direction.Axis across(Direction.Axis along) {
        return along == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
    }

    public BlockPos block(int acrossAt, int alongAt) {
        return along == Direction.Axis.X ? new BlockPos(alongAt, y, acrossAt) : new BlockPos(acrossAt, y, alongAt);
    }

    public Vec3 point(double trolley, double height, double bridge) {
        return along == Direction.Axis.X ? new Vec3(bridge, height, trolley) : new Vec3(trolley, height, bridge);
    }

    public double bridgeOf(Vec3 point) {
        return point.get(along);
    }

    public double trolleyOf(Vec3 point) {
        return point.get(across(along));
    }

    public double bridgeFrom() {
        return from + TRUCK;
    }

    public double bridgeTo() {
        return to + 1 - TRUCK;
    }

    public double trolleyFrom() {
        return low + 0.5 + TROLLEY;
    }

    public double trolleyTo() {
        return high + 0.5 - TROLLEY;
    }

    /** Where the upper end of a rod hangs with the mast just drawn in. */
    public double hook() {
        return y + 0.925;
    }

    boolean spans(Vec3 point) {
        double bridge = bridgeOf(point), trolley = trolleyOf(point);
        return bridge >= bridgeFrom() && bridge <= bridgeTo() && trolley >= trolleyFrom() && trolley <= trolleyTo();
    }

    public AABB bounds() {
        return AABB.encapsulatingFullBlocks(block(low, from), block(high, to));
    }

    /** Block cells the bridge, trolley, mast, grab and rod fill; extents are those of the models. */
    BoundingBox[] occupied(double bridge, double trolley, double drop, boolean rod) {
        double grab = hook() - drop;
        return new BoundingBox[] {
                cells(trolley - 0.42, trolley + 0.42, grab - 0.31, Math.max(grab + 0.75, y + 3.375), bridge, 0.42),
                cells(trolley - 0.24, trolley + 0.24, rod ? grab - ROD : grab - 0.31, grab, bridge, 0.24),
                cells(trolley - 0.93, trolley + 0.93, y + 1.69, y + 3.375, bridge, 0.93),
                cells(trolley - 1.75, trolley + 1.75, y + 3.2, y + 5.2, bridge, 1.5),
                cells(trolley - 0.93, trolley + 0.93, y + 5.2, y + 7.2, bridge, 0.93),
                cells(low + 1, high, y + 2.25, y + 3.69, bridge, 1.5),
                cells(low - 0.79, low + 1.79, y + 1.31, y + 2.25, bridge, 2),
                cells(high - 0.79, high + 1.79, y + 1.31, y + 2.25, bridge, 2) };
    }

    private BoundingBox cells(double acrossFrom, double acrossTo, double bottom, double top, double bridge, double half) {
        Vec3 from = point(acrossFrom, bottom, bridge - half), to = point(acrossTo, top, bridge + half);
        return new BoundingBox(first(from.x), first(from.y), first(from.z), last(to.x), last(to.y), last(to.z));
    }

    private static int first(double from) {
        return Mth.floor(from + 1e-6);
    }

    private static int last(double to) {
        return Mth.floor(to - 1e-6);
    }

    int[] pack() {
        return new int[] { along.ordinal(), y, low, high, from, to };
    }

    @Nullable
    static Gantry unpack(int[] packed) {
        return packed.length == 0 ? null : new Gantry(Direction.Axis.values()[packed[0]], packed[1], packed[2], packed[3], packed[4], packed[5]);
    }
}
