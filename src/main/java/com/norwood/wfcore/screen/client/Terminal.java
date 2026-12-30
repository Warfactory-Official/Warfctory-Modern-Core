package com.norwood.wfcore.screen.client;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.screen.ScreenPages;
import com.wf.gemrender.ui.Canvas;

import net.minecraft.resources.ResourceLocation;

/** Text mode over a canvas: columns and rows of one fixed cell, sixteen colours. */
public final class Terminal {

    public static final int BLACK = 0xFF000000, BLUE = 0xFF0000AA, GREEN = 0xFF00AA00, CYAN = 0xFF00AAAA, RED = 0xFFAA0000,
            BROWN = 0xFFAA5500, GREY = 0xFFAAAAAA, DARK = 0xFF555555, LIGHT_BLUE = 0xFF5555FF, LIGHT_GREEN = 0xFF55FF55,
            LIGHT_CYAN = 0xFF55FFFF, LIGHT_RED = 0xFFFF5555, YELLOW = 0xFFFFFF55, WHITE = 0xFFFFFFFF;
    /** Units per cell. */
    public static final int CELL = ScreenPages.COLUMN, LINE = ScreenPages.ROW;
    private static final ResourceLocation FONT = WFCore.id("terminal");

    public final Canvas canvas;
    public final float width, height;
    public final int columns, rows;

    /** Leaves its font set on {@code canvas}. */
    public Terminal(Canvas canvas, float width, float height) {
        this.canvas = canvas.font(FONT);
        this.width = width;
        this.height = height;
        columns = ScreenPages.columns(width);
        rows = ScreenPages.rows(height);
    }

    /** Time of day of a page's {@code time}. */
    public static String clock(int ticks) {
        return "%02d:%02d".formatted((ticks / 1000 + 6) % 24, ticks % 1000 * 60 / 1000);
    }

    public void clear(int colour) {
        canvas.fill(0, 0, width, height, colour);
    }

    public void fill(int column, int row, int columns, int rows, int colour) {
        canvas.fill(column * CELL, row * LINE, (column + columns) * CELL, (row + rows) * LINE, colour);
    }

    /** A whole line, to the very edge of the glass. */
    public void line(int row, int colour) {
        canvas.fill(0, row * LINE, width, row == rows - 1 ? height : (row + 1) * LINE, colour);
    }

    public void put(int column, int row, String text, int colour) {
        glyphs(text, column * CELL, row * LINE, colour);
    }

    /** {@code text} cut to {@code columns}. */
    public void put(int column, int row, String text, int columns, int colour) {
        put(column, row, text.length() > columns ? text.substring(0, Math.max(0, columns)) : text, colour);
    }

    /** Ends before column {@code end}. */
    public void putRight(int end, int row, String text, int colour) {
        put(end - text.length(), row, text, colour);
    }

    public void putCentred(int column, int row, int columns, String text, int colour) {
        put(column + Math.max(0, (columns - text.length()) / 2), row, text, columns, colour);
    }

    /** At a free position, for text off the grid. */
    public void glyphs(String text, float x, float y, int colour) {
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) != ' ') canvas.text(text, i, i + 1, x + i * CELL, y, colour, false);
        }
    }

    /** Double line border with its title in the top edge. */
    public void box(int column, int row, int columns, int rows, String title, int ground, int border, int colour) {
        fill(column, row, columns, rows, ground);
        float left = column * CELL + 2, top = row * LINE + 6, right = (column + columns) * CELL - 2, bottom = (row + rows) * LINE - 6;
        canvas.frame(left, top, right, bottom, 1, border);
        canvas.frame(left + 3, top + 3, right - 3, bottom - 3, 1, border);
        int room = Math.min(title.length(), columns - 6);
        fill(column + 2, row, room + 2, 1, ground);
        put(column + 3, row, title, room, colour);
    }

    /** @param danger share from which the empty part is red, 1 = never */
    public void bar(int column, int row, int columns, double share, double danger, int colour) {
        float left = column * CELL, top = row * LINE + 2, end = left + columns * CELL * (float) Math.clamp(share, 0, 1);
        for (int i = 0; i < columns; i++) put(column + i, row, "░", i + 0.5 > danger * columns ? LIGHT_RED : CYAN);
        canvas.fill(left, top, Math.round(end), top + LINE - 4, colour);
    }

    /** One value a second, newest at the right edge. */
    public void graph(int column, int row, int columns, int rows, byte[] trend, double danger, int colour) {
        float left = column * CELL, top = row * LINE, high = rows * LINE, step = columns * CELL / (float) ScreenPages.TREND;
        float from = left + columns * CELL - step * trend.length, limit = Math.round(top + high * (1 - danger));
        for (int i = 0; i < trend.length; i++) {
            float bar = Math.max(2, Math.round(high * trend[i] / Byte.MAX_VALUE / 2) * 2);
            canvas.fill(from + i * step, top + high - bar, from + (i + 1) * step, top + high, colour);
        }
        canvas.dashed(left, limit, left + columns * CELL, limit, 1, 4, 4, LIGHT_RED);
    }

    public void button(ScreenPages.Button at, String text, int ground, int colour, boolean hovered) {
        float right = at.x() + at.width(), bottom = at.y() + at.height();
        boolean raised = at.height() > LINE;
        if (raised) {
            canvas.fill(at.x() + 6, at.y() + 10, right, bottom - 2, BLACK);
            right -= 6;
            bottom -= 10;
        }
        float top = raised ? at.y() + 4 : at.y();
        canvas.fill(at.x(), top, right, bottom, hovered ? WHITE : ground);
        glyphs(text, Math.round((at.x() + right - text.length() * CELL) / 2), Math.round((top + bottom - LINE) / 2), hovered ? BLACK : colour);
    }
}
