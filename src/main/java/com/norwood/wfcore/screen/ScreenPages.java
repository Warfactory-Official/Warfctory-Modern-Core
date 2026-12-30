package com.norwood.wfcore.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.nbt.CompoundTag;

import org.jetbrains.annotations.Nullable;

/** Where the buttons of a screen are: the one answer both the drawing client and the pressed server use. */
public final class ScreenPages {

    /** Units per character cell of a page. */
    public static final int COLUMN = 8, ROW = 16;
    /** Seconds the graph of a machine goes back. */
    public static final int TREND = 60;
    public static final float TABS = ROW;
    private static final float DENSITY = 128, SLACK = 0.01F;
    private static final Map<String, Layout> LAYOUTS = new ConcurrentHashMap<>();

    /** In the units of the page, origin top left. */
    public record Button(int id, float x, float y, float width, float height) {

        public boolean holds(float px, float py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    @FunctionalInterface
    public interface Layout {

        List<Button> buttons(CompoundTag data, float width, float height);
    }

    private ScreenPages() {}

    public static void register(String page, Layout layout) {
        LAYOUTS.put(page, layout);
    }

    /** Units per block: text shrinks slower than the screen grows, so a big wall shows more and still reads from afar. */
    public static float density(int width, int height) {
        return DENSITY / (float) Math.max(1, Math.sqrt(Math.max(width / 4.0, height / 3.0)));
    }

    public static int columns(float width) {
        return (int) ((width + SLACK) / COLUMN);
    }

    public static int rows(float height) {
        return (int) ((height + SLACK) / ROW);
    }

    public static Button cells(int id, int column, int row, int columns, int rows) {
        return new Button(id, column * COLUMN, row * ROW, columns * COLUMN, rows * ROW);
    }

    /** Units the tab strip takes off the top. */
    public static float top(int links) {
        return links > 1 ? TABS : 0;
    }

    public static List<Button> tabs(int links, float width) {
        List<Button> tabs = new ArrayList<>();
        for (int i = 0; links > 1 && i < links; i++) tabs.add(new Button(i, i * width / links, 0, width / links, TABS));
        return tabs;
    }

    public static List<Button> buttons(@Nullable CompoundTag data, float width, float height) {
        Layout layout = data == null ? null : LAYOUTS.get(data.getString("page"));
        return layout == null ? List.of() : layout.buttons(data, width, height);
    }

    /** -1 = none. */
    public static int at(List<Button> buttons, float x, float y) {
        for (Button button : buttons) {
            if (button.holds(x, y)) return button.id;
        }
        return -1;
    }
}
