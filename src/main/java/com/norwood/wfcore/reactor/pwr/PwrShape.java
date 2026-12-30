package com.norwood.wfcore.reactor.pwr;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Outer size of one vessel.
 *
 * @param side cell of the front in which the controller stands, clockwise seen from the front
 */
public record PwrShape(int wide, int tall, int deep, int side) {

    public static final int LEAST = 5, MOST = 16, MOST_INSIDE = MOST - 2;
    public static final PwrShape EXAMPLE = new PwrShape(9, 7, 7, 4);
    /** {@link #slices}: what the model replaces. */
    static final String HIDDEN = "T";
    /** Lowest layer with windows. */
    public static final int GLASS_FROM = 2;

    static boolean middle(int wide, int side) {
        return side == wide / 2 || side == (wide - 1) / 2;
    }

    /**
     * The vessel round a controller, or null. Its walls are where the core ends.
     *
     * @param seen   gets each position whose block decided
     * @param refuse gets the reason if there is none: end of a text key
     */
    @Nullable
    static PwrShape find(Level level, BlockPos controller, Direction front, Consumer<BlockPos> seen, Consumer<String> refuse) {
        BlockPos first = controller.relative(front.getOpposite());
        seen.accept(first);
        if (!PwrContent.inside(level.getBlockState(first))) {
            refuse.accept("controller");
            return null;
        }
        Direction right = front.getClockWise();
        int left = run(level, first, right.getOpposite(), seen), wide = left + 1 + run(level, first, right, seen);
        int tall = 1 + run(level, first, Direction.UP, seen), deep = 1 + run(level, first, front.getOpposite(), seen);
        if (Math.max(wide, Math.max(tall, deep)) > MOST_INSIDE) {
            refuse.accept("open");
            return null;
        }
        if (Math.min(wide, Math.min(tall, deep)) < LEAST - 2) {
            refuse.accept("small");
            return null;
        }
        if (!middle(wide + 2, left + 1)) {
            refuse.accept("middle");
            return null;
        }
        return new PwrShape(wide + 2, tall + 2, deep + 2, left + 1);
    }

    /** Cells of the core after {@code from}, at most {@link #MOST_INSIDE}. */
    private static int run(Level level, BlockPos from, Direction to, Consumer<BlockPos> seen) {
        for (int i = 1; i <= MOST_INSIDE; i++) {
            BlockPos at = from.relative(to, i);
            seen.accept(at);
            if (!PwrContent.inside(level.getBlockState(at))) return i - 1;
        }
        return MOST_INSIDE;
    }

    public int insideWide() {
        return wide - 2;
    }

    public int insideTall() {
        return tall - 2;
    }

    public int insideDeep() {
        return deep - 2;
    }

    /** Layer above the windows. */
    public int glassTo() {
        return tall - 2;
    }

    /** Whether column {@code x} of the front and back walls has windows. */
    public boolean frontGlass(int x) {
        return x > 0 && x < wide - 1 && Math.abs(2 * x - wide + 1) >= 4;
    }

    public boolean sideGlass(int back) {
        return back >= 2 && back < deep - 2;
    }

    /** For {@link com.norwood.wfcore.reactor.ReactorMachine}. */
    public String[][] slices() {
        String[][] slices = new String[deep][tall];
        for (int back = 0; back < deep; back++) {
            for (int up = 0; up < tall; up++) {
                StringBuilder row = new StringBuilder();
                for (int x = 0; x < wide; x++) row.append(cell(x, up, back));
                slices[back][up] = row.toString();
            }
        }
        return slices;
    }

    private char cell(int x, int up, int back) {
        boolean end = back == 0 || back == deep - 1, flank = x == 0 || x == wide - 1, glass = up >= GLASS_FROM && up < glassTo();
        if (up == 0) return 'C';
        if (up == tall - 1 || end && flank) return 'T';
        if (back == 0 && x == side && up <= 2) return up == 1 ? 'S' : 'B';
        if (end) return glass && frontGlass(x) ? 'G' : 'C';
        if (flank) return glass && sideGlass(back) ? 'G' : 'C';
        return 'I';
    }
}
