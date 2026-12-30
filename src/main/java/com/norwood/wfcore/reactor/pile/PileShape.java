package com.norwood.wfcore.reactor.pile;

import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Size of a pile and the channels through it. x across the front, clockwise seen from it, y up, z into the pile; fuel runs along z,
 * air along x, control rods along y.
 */
public final class PileShape {

    public static final int LEAST = 5, MOST = 15;
    private static final int BITS = 4, LOW = (1 << BITS) - 1, HEAD = 6, SCRAM_UP = 2;
    /** What a pile without saved size is. */
    public static final PileShape STANDARD = example(7, 7, 7);

    /** Why there is no pile: end of a text key and where, or null for the whole. */
    public record Refusal(String key, @Nullable BlockPos at) {}

    public final int wide, high, deep;
    /** Place of the controller in the bottom row of the front. */
    public final int controller;
    /** {@code first << 4 | second}, ascending: x, y of fuel; y, z of air; x, z of control rods. */
    private final int[] fuel, vents, controls;
    /** Per fuel channel: which column of fuel, left to right. */
    private final int[] columns;
    /** Between column i and i + 1: control rods over the whole depth count 1. */
    private final double[] banks;

    private PileShape(int wide, int high, int deep, int controller, int[] fuel, int[] vents, int[] controls) {
        this.wide = wide;
        this.high = high;
        this.deep = deep;
        this.controller = controller;
        this.fuel = fuel;
        this.vents = vents;
        this.controls = controls;
        int[] across = Arrays.stream(fuel).map(PileShape::first).distinct().toArray();
        columns = Arrays.stream(fuel).map(f -> Arrays.binarySearch(across, first(f))).toArray();
        banks = new double[Math.max(0, across.length - 1)];
        double full = (deep - 1) / 2;
        for (int i = 0; i < banks.length; i++) {
            for (int x = across[i] + 1; x < across[i + 1]; x++) {
                int plane = x;
                banks[i] += Math.min(1, Arrays.stream(controls).filter(c -> first(c) == plane).count() / full);
            }
        }
    }

    private static int first(int channel) {
        return channel >> BITS;
    }

    private static int second(int channel) {
        return channel & LOW;
    }

    /** Fuel at odd x and y, air at even y and z, control rods at even x and odd z. */
    public static PileShape example(int wide, int high, int deep) {
        return new PileShape(wide, high, deep, wide / 2, grid(1, wide, 1, high), grid(2, high, 2, deep), grid(2, wide, 1, deep));
    }

    private static int[] grid(int first, int firstEnd, int second, int secondEnd) {
        return IntStream.iterate(first, a -> a < firstEnd - 1, a -> a + 2)
                .flatMap(a -> IntStream.iterate(second, b -> b < secondEnd - 1, b -> b + 2).map(b -> a << BITS | b)).toArray();
    }

    /** For save and sync. */
    int[] pack() {
        int[] head = { wide, high, deep, controller, fuel.length, vents.length };
        return Stream.of(head, fuel, vents, controls).flatMapToInt(Arrays::stream).toArray();
    }

    static PileShape unpack(int[] saved) {
        if (saved.length < HEAD) return STANDARD;
        int air = HEAD + saved[4], rods = air + saved[5];
        return new PileShape(saved[0], saved[1], saved[2], saved[3], Arrays.copyOfRange(saved, HEAD, air), Arrays.copyOfRange(saved, air, rods),
                Arrays.copyOfRange(saved, rods, saved.length));
    }

    public int channels() {
        return fuel.length;
    }

    public int slots() {
        return fuel.length * deep;
    }

    public int channelX(int channel) {
        return first(fuel[channel]);
    }

    public int channelY(int channel) {
        return second(fuel[channel]);
    }

    /** Fuel channel at a place of the front, -1 = none. */
    public int channelAt(int x, int y) {
        return x < 0 || y < 0 || x > LOW || y > LOW ? -1 : Math.max(-1, Arrays.binarySearch(fuel, x << BITS | y));
    }

    int column(int channel) {
        return columns[channel];
    }

    /** Fuel columns side by side; between {@code i} and {@code i + 1} stand {@link #bank} control rods. */
    int columns() {
        return banks.length + 1;
    }

    double bank(int i) {
        return banks[i];
    }

    public int vents() {
        return vents.length;
    }

    public int ventY(int vent) {
        return first(vents[vent]);
    }

    public int ventZ(int vent) {
        return second(vents[vent]);
    }

    public int ventAt(int y, int z) {
        return Math.max(-1, Arrays.binarySearch(vents, y << BITS | z));
    }

    public int drives() {
        return controls.length;
    }

    public int driveX(int drive) {
        return first(controls[drive]);
    }

    public int driveZ(int drive) {
        return second(controls[drive]);
    }

    public boolean controlled(int x) {
        return Arrays.stream(controls).anyMatch(c -> first(c) == x);
    }

    public boolean aired(int y) {
        return Arrays.stream(vents).anyMatch(v -> first(v) == y);
    }

    /** Two up, one to the left of the controller seen from the front; to the right when that is the corner. */
    public int scramX() {
        return controller + 1 < wide - 1 ? controller + 1 : controller - 1;
    }

    public int scramY() {
        return SCRAM_UP;
    }

    /** For {@link com.norwood.wfcore.reactor.ReactorMachine}: index = place + 1 but for up. */
    String[][] slices() {
        String[][] slices = new String[deep + 1][high + 1];
        for (int z = -1; z < deep; z++) {
            for (int y = 0; y <= high; y++) {
                StringBuilder row = new StringBuilder();
                for (int x = -1; x < wide; x++) row.append(cell(x, y, z));
                slices[z + 1][y] = row.toString();
            }
        }
        return slices;
    }

    private char cell(int x, int y, int z) {
        boolean in = x >= 0 && y < high && z >= 0;
        if (!in) {
            if (z < 0 && x >= 0 && y < high) return channelAt(x, y) >= 0 ? 'L' : ' ';
            if (x < 0 && y < high && z >= 0) return ventAt(y, z) >= 0 ? 'W' : ' ';
            return x >= 0 && z >= 0 && Arrays.binarySearch(controls, x << BITS | z) >= 0 ? 'R' : ' ';
        }
        boolean side = x == 0 || x == wide - 1, end = z == 0 || z == deep - 1, top = y == high - 1;
        if (z == 0 && y == 0 && x == controller) return 'S';
        if (side && end || top && (side || end) || z == 0 && x == scramX() && y == scramY()) return 'X';
        if (end && channelAt(x, y) >= 0) return 'F';
        if (side && ventAt(y, z) >= 0) return 'V';
        if (top && Arrays.binarySearch(controls, x << BITS | z) >= 0) return 'C';
        return side || end || top || y == 0 ? 'B' : 'G';
    }

    /**
     * The pile a controller stands in, or null.
     *
     * @param seen   gets each position whose block decided
     * @param refuse gets the reason if there is none
     */
    @Nullable
    static PileShape find(Level level, BlockPos controller, Direction front, Consumer<BlockPos> seen, Consumer<Refusal> refuse) {
        Direction right = front.getClockWise(), behind = front.getOpposite();
        int toLeft = run(level, controller, right.getOpposite(), seen), toRight = run(level, controller, right, seen);
        if (toLeft == 0 || toRight == 0) {
            refuse.accept(new Refusal("controller", null));
            return null;
        }
        BlockPos corner = controller.relative(right, -toLeft);
        int wide = toLeft + toRight + 1, high = run(level, corner, Direction.UP, seen) + 1, deep = run(level, corner, behind, seen) + 1;
        if (Math.min(wide, Math.min(high, deep)) < LEAST || Math.max(wide, Math.max(high, deep)) > MOST) {
            refuse.accept(new Refusal(Math.min(wide, Math.min(high, deep)) < LEAST ? "small" : "large", null));
            return null;
        }
        int[] fuel = ports(level, corner, right, wide, Direction.UP, high, PileContent.FUEL_PORT.get(), seen);
        int[] vents = ports(level, corner, Direction.UP, high, behind, deep, PileContent.VENT_PORT.get(), seen);
        int[] controls = ports(level, corner.above(high - 1), right, wide, behind, deep, PileContent.CONTROL_PORT.get(), seen);
        PileShape shape = new PileShape(wide, high, deep, toLeft, fuel, vents, controls);
        String missing = fuel.length == 0 ? "no_fuel" : vents.length == 0 ? "no_air" : controls.length == 0 ? "no_rods" : null;
        if (missing != null) {
            refuse.accept(new Refusal(missing, null));
            return null;
        }
        if (shape.channelAt(shape.scramX(), shape.scramY()) >= 0) {
            refuse.accept(new Refusal("scram", corner.relative(right, shape.scramX()).above(shape.scramY())));
            return null;
        }
        for (int c = 0; c < fuel.length; c++) {
            if (!shape.controlled(shape.channelX(c)) && !shape.aired(shape.channelY(c))) continue;
            refuse.accept(new Refusal("cross", corner.relative(right, shape.channelX(c)).above(shape.channelY(c))));
            return null;
        }
        for (int v = 0; v < vents.length; v++) {
            int z = shape.ventZ(v);
            if (Arrays.stream(controls).noneMatch(c -> second(c) == z)) continue;
            refuse.accept(new Refusal("cross", corner.above(shape.ventY(v)).relative(behind, z)));
            return null;
        }
        return shape;
    }

    /** Blocks of a pile's wall in line after {@code from}. */
    private static int run(Level level, BlockPos from, Direction way, Consumer<BlockPos> seen) {
        for (int i = 1; i <= MOST; i++) {
            BlockPos pos = from.relative(way, i);
            seen.accept(pos);
            Block block = level.getBlockState(pos).getBlock();
            boolean wall = block == PileContent.BRICK.get() || block == PileContent.FUEL_PORT.get() || block == PileContent.VENT_PORT.get() ||
                    block == PileContent.CONTROL_PORT.get() || block == PileContent.GRAPHITE.get() || level.getBlockEntity(pos) instanceof MultiblockPartMachine;
            if (!wall) return i - 1;
        }
        return MOST;
    }

    private static int[] ports(Level level, BlockPos corner, Direction first, int firstEnd, Direction second, int secondEnd, Block port, Consumer<BlockPos> seen) {
        return IntStream.range(1, firstEnd - 1).flatMap(a -> IntStream.range(1, secondEnd - 1).filter(b -> {
            BlockPos pos = corner.relative(first, a).relative(second, b);
            seen.accept(pos);
            return level.getBlockState(pos).is(port);
        }).map(b -> a << BITS | b)).toArray();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PileShape shape && Arrays.equals(pack(), shape.pack());
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(pack());
    }
}
