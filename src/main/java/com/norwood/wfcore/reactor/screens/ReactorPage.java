package com.norwood.wfcore.reactor.screens;

import java.util.ArrayList;
import java.util.List;

import com.gregtechceu.gtceu.api.machine.MetaMachine;

import com.norwood.wfcore.reactor.ScramHost;
import com.norwood.wfcore.screen.MachineScreens;
import com.norwood.wfcore.screen.ScreenPages;
import com.norwood.wfcore.screen.ScreenPages.Button;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;

/**
 * Page of one kind of reactor on a control screen: map left, readings, graph and keys right, warnings, log and state below. Its text keys
 * start with {@code wfcore.screen.<id>.}.
 */
public abstract class ReactorPage<M extends MetaMachine & ScramHost> {

    static final int START = 0, STOP = 1;
    private static final int TEXT = -1, RIGHT = 28, LEAST_MAP = 10, BAR_COLUMNS = 34, LEAST_READINGS = 2, GRAPH = 5, LOG = 6, BEFORE_LOG = 16, LEAST_TILE = 6, MOST_TILE = 48;

    /** @param text end of {@code wfcore.screen.key.}, or shown as it is */
    public record Key(int id, String text, byte ground) {

        Key(int id, String text) {
            this(id, text, PageData.GREY);
        }

        Key(int id, String text, boolean lit) {
            this(id, text, lit ? PageData.YELLOW : PageData.GREY);
        }

        static Key text(String text) {
            return new Key(TEXT, text, PageData.NONE);
        }

        public boolean pressable() {
            return id != TEXT;
        }
    }

    /**
     * In cells, but {@code tile} in units.
     *
     * @param map      columns of the map
     * @param main     rows of the map
     * @param readings lines of them
     * @param graph    rows, 0 = none
     * @param last     rows of the last line of keys
     */
    public record Plan(int columns, int rows, int map, int main, int readings, int graph, int keys, int last, int tile) {

        public int log() {
            return rows - 3 - main;
        }

        public int right() {
            return columns - map;
        }

        /** First row of the keys. */
        public int keysTop() {
            return 1 + main - (keys - 1 + last);
        }

        public int graphTop() {
            return keysTop() - graph;
        }
    }

    public final String id, block;
    /** Names of the warnings. */
    public final List<String> tiles;
    final int view;

    /** @param view the first shown of the page's views */
    ReactorPage(String id, String block, int view, String... tiles) {
        this.id = id;
        this.block = block;
        this.view = view;
        this.tiles = List.of(tiles);
    }

    void register(Class<M> type) {
        ScreenPages.register(id, this::buttons);
        MachineScreens.register(type, machine -> new ReactorScreen<>(this, machine));
    }

    abstract void write(M machine, int view, PageData out);

    /** 0 to 1. */
    abstract double trend(M machine);

    /** Lines of keys over START and STOP. Reads only {@code data}. */
    abstract List<List<Key>> keys(CompoundTag data);

    /** A key was pressed that is none of START, STOP. */
    abstract void press(M machine, ReactorScreen<M> screen, int key);

    /** Every tick while a screen shows {@code machine}. */
    void watched(M machine) {}

    public final List<List<Key>> allKeys(CompoundTag data) {
        List<List<Key>> all = new ArrayList<>(keys(data));
        boolean on = data.getBoolean("on");
        all.add(List.of(new Key(START, "start", on ? PageData.GREEN : PageData.GREY), new Key(STOP, "stop", on ? PageData.GREY : PageData.RED)));
        return all;
    }

    /** Null = too small for more than the state and one number. */
    public final Plan plan(CompoundTag data, float width, float height) {
        int columns = ScreenPages.columns(width), rows = ScreenPages.rows(height), room = rows - 3, keys = allKeys(data).size();
        int lines = data.getList("readings", Tag.TAG_COMPOUND).size(), bars = data.getList("bars", Tag.TAG_COMPOUND).size();
        int log = room - BEFORE_LOG < 2 ? 0 : Math.min(LOG, room - BEFORE_LOG), main = room - log, free = main - keys - 2;
        if (free < LEAST_READINGS || columns < RIGHT + LEAST_MAP) return null;
        int wide = data.getInt("wide"), high = Math.max(1, data.getInt("high"));
        int tile = wide == 0 ? 0 : Math.min(MOST_TILE, Math.min((columns - RIGHT - 2) * ScreenPages.COLUMN / wide, (main - 2 - bars) * ScreenPages.ROW / high));
        if (wide > 0 && tile < LEAST_TILE) return null;
        int map = Mth.clamp(Math.max(2 + Mth.positiveCeilDiv(wide * tile, ScreenPages.COLUMN), bars > 0 ? BAR_COLUMNS : 0), LEAST_MAP, columns - RIGHT);
        int spare = Math.max(0, free - lines), last = spare >= 2 ? 3 : 1, graph = spare - last + 1 >= GRAPH ? spare - last + 1 : 0;
        return new Plan(columns, rows, map, main, Math.min(lines, free), graph, keys, last, tile);
    }

    private List<Button> buttons(CompoundTag data, float width, float height) {
        Plan plan = plan(data, width, height);
        List<Button> buttons = new ArrayList<>();
        if (plan == null) return buttons;
        List<List<Key>> lines = allKeys(data);
        for (int line = 0; line < lines.size(); line++) {
            for (int i = 0; i < lines.get(line).size(); i++) {
                if (lines.get(line).get(i).pressable()) buttons.add(place(plan, lines, line, i));
            }
        }
        return buttons;
    }

    /** Where key {@code i} of a line is, texts too. */
    public static Button place(Plan plan, List<List<Key>> lines, int line, int i) {
        int count = lines.get(line).size(), high = line == lines.size() - 1 ? plan.last : 1;
        float wide = (plan.right() - 1F) * ScreenPages.COLUMN / count;
        return new Button(lines.get(line).get(i).id, (plan.map + 0.5F) * ScreenPages.COLUMN + i * wide + 2, (plan.keysTop() + line) * ScreenPages.ROW + 1, wide - 4,
                high * ScreenPages.ROW - 2);
    }
}
