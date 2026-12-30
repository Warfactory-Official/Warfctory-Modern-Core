package com.norwood.wfcore.reactor.screens.client;

import java.util.List;

import com.norwood.wfcore.reactor.client.RodPainter;
import com.norwood.wfcore.reactor.screens.PageData;
import com.norwood.wfcore.reactor.screens.ReactorPage;
import com.norwood.wfcore.screen.ScreenLog;
import com.norwood.wfcore.screen.ScreenPages;
import com.norwood.wfcore.screen.client.PagePainter;
import com.norwood.wfcore.screen.client.Terminal;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import static com.norwood.wfcore.screen.client.Terminal.*;

/** Draws any {@link ReactorPage}. */
public final class ReactorPagePainter implements PagePainter {

    private static final int SOCKET = 0xFF000060, LABEL = 8, NAME = 14, VALUE = 5, ICON = 16;
    /** By the constants of {@link PageData}. */
    private static final int[] COLOURS = { BLACK, BLUE, GREEN, CYAN, RED, BROWN, GREY, DARK, LIGHT_BLUE, LIGHT_GREEN, LIGHT_CYAN, LIGHT_RED, YELLOW, WHITE, 0xFFAA00AA };

    private final ReactorPage<?> page;
    private final String key;

    public ReactorPagePainter(ReactorPage<?> page) {
        this.page = page;
        key = "wfcore.screen." + page.id + ".";
    }

    @Override
    public void paint(Terminal t, CompoundTag data, List<ScreenPages.Button> buttons, boolean far, int hovered, float time) {
        ReactorPage.Plan plan = page.plan(data, t.width, t.height);
        if (far || plan == null) {
            glance(t, data, time);
            return;
        }
        t.clear(BLUE);
        t.line(0, GREY);
        t.put(1, 0, I18n.get("block.wfcore." + page.block), t.columns - 8, BLACK);
        t.putRight(t.columns - 1, 0, Terminal.clock(data.getInt("time")), BLACK);

        String view = data.getString("view");
        t.box(0, 1, plan.map(), plan.main(), I18n.get(key + "map") + (view.isEmpty() ? "" : ": " + text(view)), BLUE, LIGHT_CYAN, YELLOW);
        map(t, data, plan, time);

        int left = plan.map(), wide = plan.right();
        ListTag readings = data.getList("readings", Tag.TAG_COMPOUND);
        t.box(left, 1, wide, plan.graphTop() - 1, I18n.get("wfcore.screen.zirnox.readings"), BLUE, LIGHT_CYAN, YELLOW);
        for (int i = 0; i < plan.readings(); i++) reading(t, left + 2, 2 + i, wide - 4, readings.getCompound(i));
        if (plan.graph() > 0) {
            float limit = data.getFloat("limit");
            byte[] trend = data.getByteArray("trend");
            boolean over = trend.length > 0 && trend[trend.length - 1] >= limit * Byte.MAX_VALUE;
            t.box(left, plan.graphTop(), wide, plan.graph(), I18n.get("wfcore.screen.trend"), BLUE, LIGHT_CYAN, YELLOW);
            t.graph(left + 1, plan.graphTop() + 1, wide - 2, plan.graph() - 2, trend, limit, over ? LIGHT_RED : CYAN);
        }
        keys(t, data, plan, hovered);
        tiles(t, 1 + plan.main(), data.getByteArray("tiles"), time);
        if (plan.log() > 0) log(t, 2 + plan.main(), plan.log(), ScreenLog.read(data));
        status(t, data, time);
    }

    private static String text(String word) {
        String name = "wfcore.screen.key." + word;
        return I18n.exists(name) ? I18n.get(name) : word;
    }

    private static int blink(int colour, float time) {
        return colour == LIGHT_RED && time % 20 >= 14 ? RED : colour;
    }

    private static int over(int ground) {
        return ground == GREY || ground == YELLOW || ground == WHITE || ground == LIGHT_CYAN || ground == LIGHT_GREEN || ground == CYAN ? BLACK : WHITE;
    }

    private void keys(Terminal t, CompoundTag data, ReactorPage.Plan plan, int hovered) {
        List<List<ReactorPage.Key>> lines = page.allKeys(data);
        for (int line = 0; line < lines.size(); line++) {
            for (int i = 0; i < lines.get(line).size(); i++) {
                ReactorPage.Key each = lines.get(line).get(i);
                ScreenPages.Button at = ReactorPage.place(plan, lines, line, i);
                String name = text(each.text());
                int room = Math.max(1, (int) (at.width() / CELL));
                name = name.length() > room ? name.substring(0, room) : name;
                if (each.pressable()) {
                    int ground = COLOURS[each.ground()];
                    t.button(at, name, ground, over(ground), hovered == each.id());
                } else {
                    t.glyphs(name, Math.round(at.x() + (at.width() - name.length() * CELL) / 2), at.y() - 1, LIGHT_CYAN);
                }
            }
        }
    }

    private static void reading(Terminal t, int column, int row, int columns, CompoundTag line) {
        double share = line.getFloat("share"), danger = line.getFloat("danger");
        String value = line.getString("text");
        int colour = COLOURS[line.getByte("colour")], room = columns - LABEL - 2 - value.length();
        t.put(column, row, I18n.get("wfcore.screen.reading." + line.getString("key")), LABEL, GREY);
        if (share < 0) {
            t.putRight(column + columns, row, value, colour);
            return;
        }
        if (room > 1) t.bar(column + LABEL + 1, row, room, share, danger, colour);
        t.putRight(column + columns, row, value, danger < 1 && share >= danger ? LIGHT_RED : WHITE);
    }

    private static void map(Terminal t, CompoundTag data, ReactorPage.Plan plan, float time) {
        ListTag bars = data.getList("bars", Tag.TAG_COMPOUND);
        int inside = plan.main() - 2, tile = plan.tile(), wide = data.getInt("wide"), high = data.getInt("high"), room = wide > 0 ? inside - bars.size() : 0;
        if (wide > 0) cells(t, data, Math.round((plan.map() * CELL - wide * tile) / 2F), Math.round(2 * LINE + (room * LINE - high * tile) / 2F), tile, time);
        int step = room == 0 && inside >= 2 * bars.size() - 1 ? 2 : 1, first = 2 + room + (wide > 0 ? 0 : Math.max(0, (inside - (bars.size() - 1) * step - 1) / 2));
        for (int i = 0; i < bars.size() && first + i * step < 2 + inside; i++) bar(t, 2, first + i * step, plan.map() - 4, bars.getCompound(i));
    }

    private static void bar(Terminal t, int column, int row, int columns, CompoundTag line) {
        String word = line.getString("key"), name = I18n.exists(word) ? I18n.get(word) : text(word);
        int label = word.startsWith("#") ? 3 : Math.min(word.contains(".") || columns < 24 ? NAME : 4, columns / 2);
        double share = line.getFloat("share"), danger = line.getFloat("danger");
        t.put(column, row, name, label, GREY);
        if (word.equals("empty")) return;
        int room = columns - label - 2 - VALUE;
        if (room > 0) t.bar(column + label + 1, row, room, share, danger, COLOURS[line.getByte("colour")]);
        t.putRight(column + columns, row, line.getString("text"), danger < 1 && share >= danger ? LIGHT_RED : WHITE);
    }

    private static void cells(Terminal t, CompoundTag data, int left, int top, int tile, float time) {
        int wide = data.getInt("wide"), high = data.getInt("high"), size = Math.max(1, tile - 1);
        byte[] fill = data.getByteArray("fill"), share = data.getByteArray("share"), frame = data.getByteArray("frame"), rods = data.getByteArray("rods");
        int[] kinds = data.getIntArray("kinds");
        ListTag text = data.getList("text", Tag.TAG_STRING);
        if (data.contains("hull")) t.canvas.frame(left - 4, top - 4, left + wide * tile + 3, top + high * tile + 3, 2, blink(COLOURS[data.getByte("hull")], time));
        for (int i = 0; i < Math.min(fill.length, wide * high); i++) {
            if (fill[i] == PageData.NONE) continue;
            int x = left + i % wide * tile, y = top + i / wide * tile, ground = blink(COLOURS[fill[i]], time);
            boolean icon = i < rods.length && kinds[i] != 0 && size >= ICON;
            t.canvas.fill(x, y, x + size, y + size, SOCKET);
            if (icon) RodPainter.rod(t, rods[i], kinds[i], x + size / 2F, y + size / 2F, size / ICON, time);
            else if (share[i] > 0) t.canvas.fill(x, y, x + size, y + Math.max(1, Math.round(size * share[i] / 100F)), ground);
            if (frame[i] != PageData.NONE && size >= 5) t.canvas.frame(x, y, x + size, y + size, 1, blink(COLOURS[frame[i]], time));
            String words = icon || i >= text.size() ? "" : text.getString(i);
            if (words.isEmpty() || words.length() * CELL > size - 2 || size < LINE - 2) continue;
            t.glyphs(words, Math.round(x + (size - words.length() * CELL) / 2F), Math.round(y + (size - LINE) / 2F), share[i] > 50 ? over(ground) : WHITE);
        }
    }

    private void tiles(Terminal t, int row, byte[] lit, float time) {
        t.line(row, BLACK);
        for (int i = 0; i < lit.length; i++) {
            int from = i * t.columns / lit.length, to = (i + 1) * t.columns / lit.length;
            boolean alarm = lit[i] == ScreenLog.ALARM;
            t.canvas.fill(from * CELL + 1, row * LINE + 1, to * CELL - 1, (row + 1) * LINE - 1, lit[i] == 0 ? DARK : alarm ? blink(LIGHT_RED, time) : YELLOW);
            t.putCentred(from, row, to - from, I18n.get(key + "tile." + page.tiles.get(i)), lit[i] == 0 ? GREY : alarm ? WHITE : BLACK);
        }
    }

    private static void log(Terminal t, int row, int rows, ListTag lines) {
        t.canvas.fill(0, row * LINE, t.width, (row + rows) * LINE, BLACK);
        for (int i = 0; i < Math.min(rows, lines.size()); i++) {
            CompoundTag line = lines.getCompound(i);
            t.put(1, row + i, Terminal.clock(line.getInt("time")), GREY);
            t.put(7, row + i, I18n.get(line.getString("key"), line.getInt("value")), t.columns - 8, switch (line.getInt("weight")) {
                case ScreenLog.ALARM -> LIGHT_RED;
                case ScreenLog.WARNING -> YELLOW;
                default -> LIGHT_GREEN;
            });
        }
    }

    private static int colour(CompoundTag data) {
        return switch (data.getInt("weight")) {
            case ScreenLog.CALM -> LIGHT_GREEN;
            case ScreenLog.WARNING -> YELLOW;
            case ScreenLog.ALARM -> LIGHT_RED;
            default -> GREY;
        };
    }

    private static void status(Terminal t, CompoundTag data, float time) {
        int weight = data.getInt("weight");
        boolean alarm = weight == ScreenLog.ALARM, flash = alarm && time % 20 < 6;
        String text = I18n.get(data.getString("state"), data.getInt("value"));
        if (text.length() > t.columns && text.contains(":")) text = text.substring(0, text.indexOf(':'));
        if (text.length() > t.columns) text = I18n.get("wfcore.screen.weight." + weight);
        t.line(t.rows - 1, flash ? WHITE : alarm ? RED : weight == ScreenLog.WARNING ? YELLOW : CYAN);
        t.putCentred(0, t.rows - 1, t.columns, text, flash ? RED : alarm ? WHITE : BLACK);
    }

    private void glance(Terminal whole, CompoundTag data, float time) {
        float scale = Math.max(1, (float) Math.floor(Math.min(whole.columns / 14F, whole.rows / 7F)));
        whole.canvas.push().scale(scale);
        Terminal t = new Terminal(whole.canvas, whole.width / scale, whole.height / scale);
        t.clear(BLUE);
        t.line(0, GREY);
        String name = I18n.get("block.wfcore." + page.block), brief = "wfcore.screen.short." + page.id;
        t.putCentred(0, 0, t.columns, name.length() > t.columns && I18n.exists(brief) ? I18n.get(brief) : name, BLACK);
        String big = data.getString("big");
        int size = Math.max(1, Math.min(t.columns / Math.max(1, big.length()), t.rows - 3));
        t.canvas.push().translate(Math.round((t.width - big.length() * CELL * size) / 2), Math.round(LINE + (t.height - 2 * LINE - size * LINE) / 2)).scale(size);
        t.glyphs(big, 0, 0, colour(data));
        t.canvas.pop();
        t.putCentred(0, 1, t.columns, I18n.get("wfcore.screen.reading." + data.getString("big_key")), LIGHT_CYAN);
        status(t, data, time);
        whole.canvas.pop();
    }
}
