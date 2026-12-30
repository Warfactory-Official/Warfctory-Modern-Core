package com.norwood.wfcore.reactor.zirnox.client;

import java.util.List;

import com.norwood.wfcore.reactor.RodHost;
import com.norwood.wfcore.reactor.client.RodPainter;
import com.norwood.wfcore.reactor.zirnox.ZirnoxPage;
import com.norwood.wfcore.screen.ScreenLog;
import com.norwood.wfcore.screen.ScreenPages;
import com.norwood.wfcore.screen.client.PagePainter;
import com.norwood.wfcore.screen.client.Terminal;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import static com.norwood.wfcore.screen.client.Terminal.*;

public final class ZirnoxPainter implements PagePainter {

    private static final String KEY = "wfcore.screen.zirnox.";
    private static final String[] TILES = { "pressure", "heat", "co2", "steam", "rod", "burst" };
    private static final int GRID = 7, GRAPHITE = 0xFF000080;

    @Override
    public void paint(Terminal t, CompoundTag data, List<ScreenPages.Button> buttons, boolean far, int hovered, float time) {
        ZirnoxPage.Plan plan = ZirnoxPage.plan(t.width, t.height);
        if (far || plan == null) {
            glance(t, data, time);
            return;
        }
        double warn = data.getFloat("warn"), heat = data.getFloat("heat"), pressure = data.getFloat("pressure");
        t.clear(BLUE);
        t.line(0, GREY);
        t.put(1, 0, I18n.get("block.wfcore.zirnox"), BLACK);
        t.putCentred(0, 0, t.columns, I18n.get(KEY + "title"), BLACK);
        t.putRight(t.columns - 1, 0, Terminal.clock(data.getInt("time")), BLACK);

        int left = plan.split(), wide = t.columns - left, inner = left + 2, end = t.columns - 2, room = wide - 4;
        t.box(0, 1, left, plan.main(), I18n.get(KEY + "map"), BLUE, LIGHT_CYAN, YELLOW);
        rods(t, data.getByteArray("rods"), data.getIntArray("kinds"), plan, time);

        t.box(left, 1, wide, plan.readings(), I18n.get(KEY + "readings"), BLUE, LIGHT_CYAN, YELLOW);
        reading(t, inner, 2, room, "heat", data.getInt("degrees") + "°C", heat, warn, heat >= warn ? LIGHT_RED : LIGHT_GREEN);
        reading(t, inner, 3, room, "pressure", "%.1f bar".formatted(data.getFloat("bar")), pressure, warn, pressure >= warn ? LIGHT_RED : LIGHT_GREEN);
        double full = data.getInt("capacity");
        reading(t, inner, 4, room, "co2", data.getInt("co2") + " mB", data.getInt("co2") / full, 1, LIGHT_CYAN);
        t.put(inner, 5, I18n.get(KEY + "target"), GREY);
        t.put(inner + 9, 5, Integer.toString(data.getInt("target")), WHITE);
        t.button(buttons.get(ZirnoxPage.LESS), "-", GREY, BLACK, hovered == ZirnoxPage.LESS);
        t.button(buttons.get(ZirnoxPage.MORE), "+", GREY, BLACK, hovered == ZirnoxPage.MORE);
        t.put(inner, 6, I18n.get(KEY + "output"), GREY);
        t.putRight(end, 6, data.getInt("output") + " EU/t", data.getInt("output") > 0 ? LIGHT_GREEN : GREY);

        if (plan.graph()) {
            int top = 1 + plan.readings(), high = plan.main() - plan.readings() - plan.keys();
            t.box(left, top, wide, high, I18n.get(KEY + "trend"), BLUE, LIGHT_CYAN, YELLOW);
            t.graph(left + 1, top + 1, wide - 2, high - 2, data.getByteArray("trend"), warn, pressure >= warn ? LIGHT_RED : CYAN);
        }
        boolean on = data.getBoolean("on");
        t.button(buttons.get(ZirnoxPage.START), I18n.get("wfcore.screen.start"), on ? GREEN : GREY, on ? WHITE : BLACK, hovered == ZirnoxPage.START);
        t.button(buttons.get(ZirnoxPage.STOP), I18n.get("wfcore.screen.stop"), on ? GREY : RED, on ? BLACK : WHITE, hovered == ZirnoxPage.STOP);

        warnings(t, 1 + plan.main(), data, heat >= warn, pressure >= warn, time);
        if (plan.log() > 0) log(t, 2 + plan.main(), plan.log(), ScreenLog.read(data));
        status(t, data, time);
    }

    private static void glance(Terminal whole, CompoundTag data, float time) {
        float scale = Math.max(1, (float) Math.floor(Math.min(whole.columns / 14F, whole.rows / 7F)));
        whole.canvas.push().scale(scale);
        Terminal t = new Terminal(whole.canvas, whole.width / scale, whole.height / scale);
        t.clear(BLUE);
        t.line(0, GREY);
        t.putCentred(0, 0, t.columns, I18n.get("block.wfcore.zirnox"), BLACK);
        double pressure = data.getFloat("pressure"), heat = data.getFloat("heat"), most = Math.max(pressure, heat);
        String share = Math.round(100 * most) + "%";
        int size = Math.max(1, Math.min(t.columns / share.length(), t.rows - 3));
        float y = LINE + (t.height - 2 * LINE - size * LINE) / 2;
        t.canvas.push().translate(Math.round((t.width - share.length() * CELL * size) / 2), Math.round(y)).scale(size);
        t.glyphs(share, 0, 0, colour(data));
        t.canvas.pop();
        t.putCentred(0, 1, t.columns, I18n.get(KEY + (pressure >= heat ? "pressure" : "heat")), LIGHT_CYAN);
        status(t, data, time);
        whole.canvas.pop();
    }

    private static int colour(CompoundTag data) {
        return switch (data.getString("state")) {
            case "running" -> LIGHT_GREEN;
            case "scrammed" -> YELLOW;
            case "unfuelled" -> GREY;
            default -> LIGHT_RED;
        };
    }

    private static void reading(Terminal t, int column, int row, int columns, String key, String value, double share, double danger, int colour) {
        t.put(column, row, I18n.get(KEY + key), 8, GREY);
        t.bar(column + 9, row, columns - 18, share, danger, colour);
        t.putRight(column + columns, row, value, danger < 1 && share >= danger ? LIGHT_RED : WHITE);
    }

    private static void warnings(Terminal t, int row, CompoundTag data, boolean hot, boolean pressed, float time) {
        boolean spent = false;
        for (byte rod : data.getByteArray("rods")) spent |= rod == RodHost.SPENT;
        boolean[] lit = { pressed, hot, data.getInt("co2") < data.getInt("target") / 2, data.getString("state").equals("dry"), spent, data.getInt("burst") > 0 };
        t.line(row, BLACK);
        for (int i = 0; i < TILES.length; i++) {
            int from = i * t.columns / TILES.length, to = (i + 1) * t.columns / TILES.length;
            boolean alarm = i != 2 && i != 4, dim = alarm && time % 20 >= 14;
            int ground = !lit[i] ? DARK : !alarm ? YELLOW : dim ? RED : LIGHT_RED;
            t.canvas.fill(from * CELL + 1, row * LINE + 1, to * CELL - 1, (row + 1) * LINE - 1, ground);
            t.putCentred(from, row, to - from, I18n.get(KEY + "tile." + TILES[i]), !lit[i] ? GREY : alarm ? WHITE : BLACK);
        }
    }

    private static void log(Terminal t, int row, int rows, ListTag lines) {
        t.fill(0, row, t.columns, rows, BLACK);
        t.canvas.fill(0, row * LINE, t.width, (row + rows) * LINE, BLACK);
        for (int i = 0; i < Math.min(rows, lines.size()); i++) {
            CompoundTag line = lines.getCompound(i);
            int colour = switch (line.getInt("weight")) {
                case ScreenLog.ALARM -> LIGHT_RED;
                case ScreenLog.WARNING -> YELLOW;
                default -> LIGHT_GREEN;
            };
            t.put(1, row + i, Terminal.clock(line.getInt("time")), GREY);
            t.put(7, row + i, I18n.get("wfcore.screen.log." + line.getString("key"), line.getInt("value")), t.columns - 8, colour);
        }
    }

    private static void status(Terminal t, CompoundTag data, float time) {
        int row = t.rows - 1, burst = data.getInt("burst"), colour = colour(data);
        boolean flash = burst > 0 && time % 10 < 5;
        t.line(row, burst > 0 ? flash ? WHITE : RED : switch (colour) {
            case LIGHT_RED -> RED;
            case YELLOW -> YELLOW;
            default -> CYAN;
        });
        String text = burst > 0 ? I18n.get(KEY + "bursting", burst) : I18n.get(KEY + "state." + data.getString("state"));
        t.putCentred(0, row, t.columns, text, flash ? RED : colour == LIGHT_RED ? WHITE : BLACK);
    }

    private static void rods(Terminal t, byte[] rods, int[] kinds, ZirnoxPage.Plan plan, float time) {
        int tile = plan.tile() * LINE, slot = 0;
        float left = CELL, top = 2 * LINE + (plan.main() - 2 - GRID * plan.tile()) * LINE / 2;
        for (int row = 0; row < GRID; row++) {
            for (int column = 0; column < GRID; column++) {
                float x = left + column * tile, y = top + row * tile;
                if ((row + column) % 2 != 0) {
                    if (slot < rods.length) RodPainter.rod(t, rods[slot], kinds[slot++], x + tile / 2F, y + tile / 2F, plan.tile(), time);
                } else if (Math.abs(row - GRID / 2) + Math.abs(column - GRID / 2) < 5) {
                    t.canvas.fill(x + 1, y + 1, x + tile - 1, y + tile - 1, GRAPHITE);
                }
            }
        }
    }
}
