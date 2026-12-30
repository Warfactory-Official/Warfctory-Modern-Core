package com.norwood.wfcore.reactor.screens;

import java.util.Arrays;

import com.norwood.wfcore.reactor.RodHost;
import com.norwood.wfcore.screen.ScreenLog;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

/** Writes what a {@link ReactorPage} shows. Colours are the constants below, {@code danger} is the share of a bar from which it is red, 1 = never. */
public final class PageData {

    public static final byte NONE = -1, BLACK = 0, BLUE = 1, GREEN = 2, CYAN = 3, RED = 4, BROWN = 5, GREY = 6, DARK = 7, LIGHT_BLUE = 8, LIGHT_GREEN = 9,
            LIGHT_CYAN = 10, LIGHT_RED = 11, YELLOW = 12, WHITE = 13, MAGENTA = 14;
    /** Weight of a state, next to those of {@link ScreenLog}: nothing goes on. */
    public static final int DULL = 3;
    private static final int FULL = 100;

    final CompoundTag tag;
    private final ListTag readings = new ListTag(), bars = new ListTag();

    PageData(CompoundTag tag) {
        this.tag = tag;
        tag.put("readings", readings);
        tag.put("bars", bars);
    }

    /** @param key translation key, given {@code value} */
    public void state(String key, int value, int weight) {
        tag.putString("state", key);
        tag.putInt("value", value);
        tag.putInt("weight", weight);
    }

    /** What the screen shows from afar. */
    public void big(String reading, String text) {
        tag.putString("big", text);
        tag.putString("big_key", reading);
    }

    /** Heading of the map, end of {@code wfcore.screen.key.}. */
    public void view(String key) {
        tag.putString("view", key);
    }

    /** Share of the graph from which on it is too much. */
    public void limit(double danger) {
        tag.putFloat("limit", (float) danger);
    }

    /** One per name in {@link ReactorPage#tiles}: a {@link ScreenLog} weight, 0 = dark. */
    public void tiles(int... lit) {
        byte[] tiles = new byte[lit.length];
        for (int i = 0; i < lit.length; i++) tiles[i] = (byte) lit[i];
        tag.putByteArray("tiles", tiles);
    }

    public void reading(String key, String text, byte colour) {
        reading(key, text, -1, 1, colour);
    }

    public void reading(String key, String text, double share, double danger, byte colour) {
        readings.add(row(key, text, share, danger, colour));
    }

    /** A line under the cells. {@code label} is translated if it can be. */
    public void bar(String label, String text, double share, double danger, byte colour) {
        bars.add(row(label, text, share, danger, colour));
    }

    private static CompoundTag row(String key, String text, double share, double danger, byte colour) {
        CompoundTag row = new CompoundTag();
        row.putString("key", key);
        row.putString("text", text);
        row.putFloat("share", (float) share);
        row.putFloat("danger", (float) danger);
        row.putByte("colour", colour);
        return row;
    }

    /** Line round the cells. */
    public void hull(byte colour) {
        tag.putByte("hull", colour);
    }

    public Cells cells(int wide, int high) {
        return new Cells(wide, high);
    }

    public static byte heat(double share, double danger) {
        double part = share / danger;
        return part >= 1 ? LIGHT_RED : part >= 0.75 ? YELLOW : part >= 0.4 ? GREEN : part >= 0.1 ? CYAN : DARK;
    }

    /** Left in a rod: colour of its cell. */
    public static byte left(double share) {
        return share > 0.6 ? GREEN : share > 0.3 ? YELLOW : RED;
    }

    /** The map: cells from the top left, as the operator in front of the machine sees them. Call {@link #send}. */
    public final class Cells {

        private final int wide;
        private final byte[] fill, share, frame, rods;
        private final int[] kinds;
        private final String[] text;
        private boolean icons, written;

        private Cells(int wide, int high) {
            this.wide = wide;
            int size = wide * high;
            fill = new byte[size];
            share = new byte[size];
            frame = new byte[size];
            rods = new byte[size];
            kinds = new int[size];
            text = new String[size];
            Arrays.fill(fill, NONE);
            Arrays.fill(frame, NONE);
            Arrays.fill(rods, RodHost.NO_ROD);
            Arrays.fill(text, "");
            tag.putInt("wide", wide);
            tag.putInt("high", high);
        }

        public Cells fill(int x, int y, byte colour) {
            return fill(x, y, colour, 1);
        }

        /** @param part filled, from the top */
        public Cells fill(int x, int y, byte colour, double part) {
            fill[y * wide + x] = colour;
            share[y * wide + x] = (byte) Math.round(FULL * Math.clamp(part, 0, 1));
            return this;
        }

        public Cells frame(int x, int y, byte colour) {
            frame[y * wide + x] = colour;
            return this;
        }

        public Cells text(int x, int y, String shown) {
            text[y * wide + x] = shown;
            written = true;
            return this;
        }

        /** Picture of an item where cells are large enough; {@code left} as {@link RodHost#rodShare}. */
        public Cells rod(int x, int y, int item, byte left) {
            kinds[y * wide + x] = item;
            rods[y * wide + x] = left;
            icons = true;
            return this;
        }

        public void send() {
            tag.putByteArray("fill", fill);
            tag.putByteArray("share", share);
            tag.putByteArray("frame", frame);
            if (icons) {
                tag.putByteArray("rods", rods);
                tag.putIntArray("kinds", kinds);
            }
            if (!written) return;
            ListTag lines = new ListTag();
            for (String line : text) lines.add(StringTag.valueOf(line));
            tag.put("text", lines);
        }
    }
}
