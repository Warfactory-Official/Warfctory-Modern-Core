package com.norwood.wfcore.reactor.crane.client;

import java.util.List;

import com.norwood.wfcore.reactor.client.RodPainter;
import com.norwood.wfcore.reactor.crane.CraneMachine;
import com.norwood.wfcore.reactor.crane.CranePage;
import com.norwood.wfcore.screen.ScreenPages;
import com.norwood.wfcore.screen.client.PagePainter;
import com.norwood.wfcore.screen.client.Terminal;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;

import static com.norwood.wfcore.screen.client.Terminal.*;

public final class CranePainter implements PagePainter {

    private static final String KEY = "wfcore.screen.rod_crane.";
    private static final String[] KEYS = { "swap", "load", "unload", "auto", "clear" };
    private static final String[] PAD = { "<", ">", "^", "v", "DOWN", " UP ", "GRAB" };
    private static final int GROUND = 0xFF000080;

    @Override
    public void paint(Terminal t, CompoundTag data, List<ScreenPages.Button> buttons, boolean far, int hovered, float time) {
        t.clear(BLUE);
        t.line(0, GREY);
        t.put(1, 0, I18n.get("block.wfcore.rod_crane"), BLACK);
        t.putRight(t.columns - 1, 0, Terminal.clock(data.getInt("time")), BLACK);
        CranePage.Plan plan = CranePage.plan(data, t.width, t.height);
        String state = data.getString("state");
        if (far || plan == null) {
            t.putCentred(0, t.rows / 2 - 1, t.columns, I18n.get(KEY + "fresh") + " " + data.getInt("fresh") + "/" + CraneMachine.SIDE, LIGHT_GREEN);
            t.putCentred(0, t.rows / 2, t.columns, I18n.get(KEY + "spent") + " " + data.getInt("spent") + "/" + CraneMachine.SIDE, YELLOW);
            status(t, state);
            return;
        }
        rods(t, data, plan, hovered, time);
        readings(t, data, plan);
        view(t, data, plan, hovered, time);
        for (ScreenPages.Button button : buttons) {
            int id = button.id();
            if (id <= CranePage.CLEAR) {
                boolean on = id == data.getInt("tool") || id == CranePage.AUTO && data.getBoolean("auto");
                t.button(button, I18n.get(KEY + KEYS[id]), on ? id == CranePage.AUTO ? GREEN : CYAN : GREY, on && id == CranePage.AUTO ? WHITE : BLACK, hovered == id);
            } else if (id <= CranePage.GRAB) {
                t.button(button, PAD[id - CranePage.LEFT], id == CranePage.GRAB ? YELLOW : GREY, BLACK, hovered == id);
            }
        }
        status(t, state);
    }

    private static void rods(Terminal t, CompoundTag data, CranePage.Plan plan, int hovered, float time) {
        String title = data.contains("reactor") ? I18n.get(data.getString("reactor")) : I18n.get(KEY + "no_reactor");
        t.box(0, 1, plan.split(), plan.main(), title, BLUE, LIGHT_CYAN, YELLOW);
        byte[] rods = data.getByteArray("rods"), marks = data.getByteArray("marks");
        int[] kinds = data.getIntArray("kinds");
        int wide = 2 * plan.tile() * CELL, high = plan.tile() * LINE;
        for (int i = 0; i < rods.length; i++) {
            float x = CELL + i % plan.grid() * wide, y = (plan.top() + i / plan.grid() * plan.tile()) * LINE;
            if (rods[i] == CranePage.NO_CHANNEL) {
                t.canvas.fill(x + 1, y + 1, x + wide - 1, y + high - 1, GROUND);
                continue;
            }
            boolean out = (marks[i] & 1) != 0, goal = (marks[i] & 2) != 0, under = (marks[i] & 4) != 0;
            if (hovered == CranePage.ROD + i && !out) t.canvas.fill(x, y, x + wide, y + high, CYAN);
            RodPainter.rod(t, rods[i], kinds[i], x + wide / 2F, y + high / 2F, plan.tile(), time);
            if (out) t.canvas.fill(x, y, x + wide, y + high, 0xC0000040);
            if (goal && time % 20 < 14) t.canvas.frame(x, y, x + wide, y + high, 2, YELLOW);
            if (under) t.canvas.frame(x, y, x + wide, y + high, 1, WHITE);
        }
    }

    private static void readings(Terminal t, CompoundTag data, CranePage.Plan plan) {
        int left = plan.split(), wide = t.columns - left, inner = left + 2, room = wide - 4, end = t.columns - 2;
        t.box(left, 1, wide, plan.below() - 1, I18n.get(KEY + "readings"), BLUE, LIGHT_CYAN, YELLOW);
        String held = data.getString("held");
        t.put(inner, 2, I18n.get(KEY + "grab"), 9, GREY);
        t.put(inner + 9, 2, held.isEmpty() ? I18n.get(KEY + "empty") : I18n.get(held), room - 9, held.isEmpty() ? GREY : WHITE);
        float deep = data.getFloat("deep"), mast = Math.max(1, data.getFloat("mast"));
        t.put(inner, 3, I18n.get(KEY + "mast"), 9, GREY);
        t.bar(inner + 9, 3, room - 18, deep / mast, 1, LIGHT_CYAN);
        t.putRight(end, 3, "%.1f m".formatted(deep), WHITE);
        store(t, inner, 4, room, "fresh", data.getInt("fresh"), 1, LIGHT_GREEN);
        store(t, inner, 5, room, "spent", data.getInt("spent"), 0.75, YELLOW);
        t.put(inner, 6, I18n.get(KEY + "orders"), 9, GREY);
        t.put(inner + 9, 6, Integer.toString(data.getInt("orders")), WHITE);
        int hot = data.getInt("hot");
        t.put(inner + 14, 6, I18n.get(KEY + "hot"), 5, GREY);
        t.putRight(end, 6, hot == 0 ? "0" : "%d, %d s".formatted(hot, data.getInt("cool")), hot == 0 ? WHITE : YELLOW);
    }

    private static void store(Terminal t, int column, int row, int room, String key, int rods, double danger, int colour) {
        t.put(column, row, I18n.get(KEY + key), 8, GREY);
        t.bar(column + 9, row, room - 18, rods / (double) CraneMachine.SIDE, danger, colour);
        t.putRight(column + room, row, rods + "/" + CraneMachine.SIDE, rods == CraneMachine.SIDE && danger < 1 ? LIGHT_RED : WHITE);
    }

    /** From above, as the operator stands: ahead is up. */
    private static void view(Terminal t, CompoundTag data, CranePage.Plan plan, int hovered, float time) {
        int left = plan.split(), pad = left + plan.viewColumns();
        t.box(left, plan.below(), plan.viewColumns(), plan.viewRows(), I18n.get(KEY + "view"), BLACK, LIGHT_CYAN, YELLOW);
        t.box(pad, plan.below(), t.columns - pad, plan.viewRows(), I18n.get(KEY + "hand"), BLUE, LIGHT_CYAN, YELLOW);
        if (!data.contains("grab")) return;
        float[] view = CranePage.view(plan), store = CranePage.inView(plan, data.getIntArray("store"), 0);
        t.canvas.fill(store[0], store[1], (store[0] + store[2]) / 2, store[3], GREEN);
        t.canvas.fill((store[0] + store[2]) / 2, store[1], store[2], store[3], BROWN);
        int[] reactors = data.getIntArray("reactors");
        for (int i = 0; i < reactors.length / 4; i++) {
            float[] at = CranePage.inView(plan, reactors, i);
            boolean on = i == data.getInt("chosen");
            t.canvas.fill(at[0], at[1], at[2], at[3], hovered == CranePage.REACTOR + i ? WHITE : on ? CYAN : DARK);
            t.glyphs(Integer.toString(i + 1), (at[0] + at[2] - CELL) / 2, (at[1] + at[3] - LINE) / 2, on ? BLACK : WHITE);
        }
        float[] grab = CranePage.inView(plan, data.getIntArray("grab"), 0);
        t.canvas.fill(view[0], grab[1] - 1, view[2], grab[1] + 1, LIGHT_RED);
        t.canvas.fill(grab[0] - 1, view[1], grab[0] + 1, view[3], LIGHT_RED);
        t.canvas.frame(grab[0] - 4, grab[1] - 4, grab[0] + 4, grab[1] + 4, 2, data.getString("held").isEmpty() ? LIGHT_RED : YELLOW);
    }

    private static void status(Terminal t, String state) {
        int ground = switch (state) {
            case "working", "idle" -> CYAN;
            case "waiting", "by_hand", "no_fresh" -> YELLOW;
            default -> RED;
        };
        t.line(t.rows - 1, ground);
        t.putCentred(0, t.rows - 1, t.columns, I18n.get(KEY + "state." + state), ground == RED ? WHITE : BLACK);
    }
}
