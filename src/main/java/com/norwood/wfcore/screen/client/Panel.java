package com.norwood.wfcore.screen.client;

import java.util.Locale;

import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;

import com.norwood.wfcore.WFCore;
import com.wf.gemrender.ui.Canvas;

/** Early computer panel over a canvas: grey bevels, black wells, 8x8 capitals. */
public final class Panel {

    public static final int GREY = 0xFFC0C0C0, NAVY = 0xFF000080, BLACK = 0xFF000000, WHITE = 0xFFFFFFFF, CYAN = 0xFF00FFFF, LIME = 0xFF00FF00,
            GREEN = 0xFF009600, FILL = 0xFF00BE3C, RED = 0xFFC80000, LIGHT_RED = 0xFFFF5555, YELLOW = 0xFFFFDC00, AMBER = 0xFFF0BE00, BLUE = 0xFF00AADC,
            OFF = 0xFF505060;
    public static final int CELL = 8, TITLE = 11, LAMP = 13;
    private static final int SHADE = 0xFF6F6F6F, EMPTY = 0xFF232323, TUBE = 0xFF141414, SAFE = 0xFF008C00, UNSAFE = 0xFFE60000;
    private static final int SEGMENT = 6, TICKS = 8, SCROLL_MS = 250, REST = 6;
    private static final ResourceLocation FONT = WFCore.id("panel");

    private final Canvas canvas;
    private final int width;

    /** Leaves its font set on {@code canvas}. */
    public Panel(Canvas canvas, int width, int height, String title) {
        this.canvas = canvas.font(FONT);
        this.width = width;
        fill(0, 0, width, height, GREY);
        fill(0, 0, width, TITLE, NAVY);
        text(3, 2, title, (width - 6) / CELL, WHITE);
    }

    public void fill(float x, float y, float w, float h, int colour) {
        canvas.fill(x, y, x + w, y + h, colour);
    }

    private void bevel(int x, int y, int w, int h, int ground, int upper, int lower) {
        fill(x, y, w, h, lower);
        fill(x, y, w - 1, h - 1, upper);
        fill(x + 1, y + 1, w - 2, h - 2, ground);
    }

    public void well(int x, int y, int w, int h) {
        bevel(x, y, w, h, BLACK, SHADE, WHITE);
    }

    public void text(int x, int y, String text, int colour) {
        String capitals = text.toUpperCase(Locale.ROOT);
        for (int i = 0; i < capitals.length(); i++) {
            if (capitals.charAt(i) != ' ') {
                canvas.text(capitals, i, i + 1, x + i * CELL, y, colour, false);
            }
        }
    }

    /** Longer than {@code room} letters: runs along, resting at both ends. */
    public void text(int x, int y, String text, int room, int colour) {
        int over = text.length() - room;
        if (over > 0) {
            int at = Math.clamp(Util.getMillis() / SCROLL_MS % (over + 2 * REST) - REST, 0, over);
            text = text.substring(at, at + room);
        }
        text(x, y, text, colour);
    }

    public void right(int end, int y, String text, int colour) {
        text(end - text.length() * CELL, y, text, colour);
    }

    public void centred(int x, int y, int w, String text, int colour) {
        text(x + (w - text.length() * CELL) / 2, y, text, colour);
    }

    public void large(int x, int y, int scale, String text, int colour) {
        canvas.push().translate(x, y).scale(scale);
        text(0, 0, text, colour);
        canvas.pop();
    }

    public void bar(int x, int y, int w, int h, float share, int colour) {
        fill(x, y, w, h, EMPTY);
        int segments = w / SEGMENT;
        for (int i = 0; i < Math.round(segments * share); i++) {
            fill(x + i * SEGMENT, y, SEGMENT - 1, h, colour);
        }
    }

    /**
     * Upright, its name above and its value in a well below.
     *
     * @param low share below which the scale is red
     */
    public void gauge(int x, int y, int w, int h, String name, String value, float share, float low, int colour) {
        int high = h - 2, red = Math.round(high * low), full = Math.round(high * share), box = Math.max(w, value.length() * CELL) + 4;
        centred(x, y - 10, w, name, BLACK);
        bevel(x, y, w, h, TUBE, SHADE, WHITE);
        fill(x + 1, y + 1, 4, high - red, SAFE);
        fill(x + 1, y + 1 + high - red, 4, red, UNSAFE);
        if (full > 0) {
            fill(x + 6, y + 1 + high - full, w - 7, full, colour);
            fill(x + 6, y + 1 + high - full, w - 7, 1, WHITE);
        }
        for (int i = 1; i < TICKS; i++) {
            fill(x + 5, y + 1 + high * i / TICKS, 3, 1, WHITE);
        }
        well(x + (w - box) / 2, y + h + 3, box, 12);
        centred(x, y + h + 5, w, value, share < low ? LIGHT_RED : LIME);
    }

    public void lamp(int x, int y, int w, String text, int colour) {
        bevel(x, y, w, LAMP, colour, WHITE, SHADE);
        text(x + Math.max(3, (w - text.length() * CELL) / 2), y + 3, text, (w - 6) / CELL, colour == YELLOW || colour == GREY ? BLACK : WHITE);
    }
}
