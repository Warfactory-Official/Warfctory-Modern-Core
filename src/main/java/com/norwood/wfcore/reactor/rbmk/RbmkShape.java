package com.norwood.wfcore.reactor.rbmk;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import static com.norwood.wfcore.reactor.rbmk.RbmkSim.*;

/** Columns of one core and the wall round them. Side counts clockwise seen from the front, back away from it; the controller is 0, 0. */
public final class RbmkShape {

    public static final int HEIGHT = 4, LEAST = 3;
    /** {@link #slices}: bottom of the wall, wall above it; a column is {@code '0' + type}. */
    static final char BASE = 'F', WALL = 'W';
    static final String HIDDEN = WALL + "123456789:";

    /** Neutrons fly straight: only what stands between two fuel channels of a row or file does anything. */
    public static final RbmkShape EXAMPLE = of("RRRRRRRRR", "RFCFCFCFR", "RCSGSGSCR", "RFCFCFCFR", "RCSCSCSCR", "RFCFCFCFR",
            "RCSGSGSCR", "RFCFCFCFR", "RRRRRRRRR");

    /** {@link RbmkSim} type per grid position. */
    final byte[] types;
    /** Grid position 0. */
    final int side, back;
    public final int wide, deep;

    RbmkShape(byte[] types, int side, int back) {
        this.types = types;
        this.side = side;
        this.back = back;
        int wide = 0, deep = 0;
        for (int i = 0; i < SIZE; i++) {
            if (types[i] == NONE) continue;
            wide = Math.max(wide, i % WIDTH + 1);
            deep = Math.max(deep, i / WIDTH + 1);
        }
        this.wide = wide;
        this.deep = deep;
    }

    /**
     * Core with its controller in front of the middle of the first row.
     *
     * @param rows front to back; F fuel, S steam, C control, A automatic, G graphite, R reflector, B absorber, X cooler, I irradiation,
     *             P plain, anything else no column
     */
    public static RbmkShape of(String... rows) {
        byte[] types = new byte[SIZE];
        for (int z = 0; z < rows.length; z++) {
            for (int x = 0; x < rows[z].length(); x++) types[z * WIDTH + x] = (byte) (" PFSCAGRBXI".indexOf(rows[z].charAt(x)) & 15);
        }
        for (int i = 0; i < SIZE; i++) if (types[i] == 15) types[i] = NONE;
        return new RbmkShape(types, -(rows[0].length() / 2), 1);
    }

    /**
     * The core behind a controller, or null.
     *
     * @param seen   gets each position whose block decided
     * @param refuse gets the reason if there is none: end of a text key
     */
    @Nullable
    static RbmkShape find(Level level, BlockPos controller, Direction front, Consumer<BlockPos> seen, Consumer<String> refuse) {
        Direction right = front.getClockWise(), behind = front.getOpposite();
        Map<Long, Byte> found = new HashMap<>();
        ArrayDeque<int[]> open = new ArrayDeque<>();
        open.add(new int[] { 0, 1 });
        int left = 0, most = 0, near = 1, far = 1;
        while (!open.isEmpty()) {
            int[] at = open.poll();
            long key = key(at[0], at[1]);
            if (found.containsKey(key)) continue;
            BlockPos pos = controller.relative(right, at[0]).below().relative(behind, at[1]);
            byte type = RbmkContent.columnType(level.getBlockState(pos).getBlock());
            found.put(key, type);
            seen.accept(pos);
            if (type == NONE) continue;
            left = Math.min(left, at[0]);
            most = Math.max(most, at[0]);
            near = Math.min(near, at[1]);
            far = Math.max(far, at[1]);
            if (most - left >= WIDTH || far - near >= WIDTH) {
                refuse.accept("large");
                return null;
            }
            for (Direction to : Direction.Plane.HORIZONTAL) open.add(new int[] { at[0] + to.getStepX(), at[1] + to.getStepZ() });
        }
        if (found.get(key(0, 1)) == NONE || found.getOrDefault(key(0, 0), NONE) != NONE) {
            refuse.accept("controller");
            return null;
        }
        byte[] types = new byte[SIZE];
        for (int z = near; z <= far; z++) {
            for (int x = left; x <= most; x++) types[(z - near) * WIDTH + x - left] = found.getOrDefault(key(x, z), NONE);
        }
        RbmkShape shape = new RbmkShape(types, left, near);
        if (shape.wide < LEAST || shape.deep < LEAST) {
            refuse.accept("small");
            return null;
        }
        if (shape.hollow()) {
            refuse.accept("hole");
            return null;
        }
        return shape;
    }

    private static long key(int side, int back) {
        return (long) side << 32 | back & 0xFFFFFFFFL;
    }

    /** Way from the controller to grid position 0, clockwise seen from the front. */
    public int side() {
        return side;
    }

    /** And away from the front. */
    public int back() {
        return back;
    }

    public byte type(int x, int z) {
        return x < 0 || z < 0 || x >= WIDTH || z >= WIDTH ? NONE : types[z * WIDTH + x];
    }

    public boolean column(int x, int z) {
        return type(x, z) != NONE;
    }

    /** Next to a column, corners included. */
    public boolean wall(int x, int z) {
        if (column(x, z)) return false;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) if (column(x + dx, z + dz)) return true;
        return false;
    }

    /** The wall block over which the controller stands. */
    public boolean controller(int x, int z) {
        return side + x == 0 && back + z == 0;
    }

    private boolean hollow() {
        boolean[][] outside = new boolean[deep + 2][wide + 2];
        ArrayDeque<int[]> open = new ArrayDeque<>();
        open.add(new int[] { 0, 0 });
        int reached = 0;
        while (!open.isEmpty()) {
            int[] at = open.poll();
            if (at[0] < 0 || at[1] < 0 || at[0] > wide + 1 || at[1] > deep + 1 || outside[at[1]][at[0]] || column(at[0] - 1, at[1] - 1)) continue;
            outside[at[1]][at[0]] = true;
            reached++;
            for (Direction to : Direction.Plane.HORIZONTAL) open.add(new int[] { at[0] + to.getStepX(), at[1] + to.getStepZ() });
        }
        int columns = 0;
        for (byte type : types) if (type != NONE) columns++;
        return reached + columns < (wide + 2) * (deep + 2);
    }

    /** For {@link com.norwood.wfcore.reactor.ReactorMachine}. */
    public String[][] slices() {
        String[][] slices = new String[deep + 2][HEIGHT];
        for (int z = -1; z <= deep; z++) {
            for (int up = 0; up < HEIGHT; up++) {
                StringBuilder row = new StringBuilder();
                for (int x = -1; x <= wide; x++) {
                    if (up == 1 && controller(x, z)) row.append('S');
                    else if (column(x, z)) row.append((char) ('0' + type(x, z)));
                    else row.append(!wall(x, z) ? ' ' : up == 0 ? BASE : WALL);
                }
                slices[z + 1][up] = row.toString();
            }
        }
        return slices;
    }

    boolean is(byte[] types, int side, int back) {
        return this.side == side && this.back == back && Arrays.equals(this.types, types);
    }
}
