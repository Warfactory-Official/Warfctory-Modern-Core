package com.norwood.wfcore.reactor.watz.client;

import com.norwood.wfcore.reactor.watz.WatzMachine;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

import static com.norwood.wfcore.reactor.client.DeskPaint.*;
import static com.norwood.wfcore.reactor.watz.WatzDesk.*;

/** Paint of {@link com.norwood.wfcore.reactor.watz.WatzDesk}. */
public final class WatzDeskPainter {

    private static final String KEY = "wfcore.reactor.watz.desk.";
    private static final int BRIGHT = 0xFF7D909F, DARK = 0xFF2E3943, WELL = 0xFF3A4651, BRASS = 0xFFC2A15A, BRASS_DARK = 0xFF7A6232,
            STEEL = 0xFF9AA4AA, IRON = 0xFF626B71, COOL = 0xFF3F7FB0, WARM = 0xFF4FA35C, SLUDGE = 0xFF6F8A35;
    private static final int HEAT_DIAL = 26, DIAL = 18;
    private static final ResourceLocation SHEET = sheet("watz");

    private WatzDeskPainter() {}

    public static void paint(GuiGraphics g, int x, int y, WatzMachine watz) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        blit(g, SHEET, 0, 0, 0, 0, WIDTH, HEIGHT);
        if (watz.isFormed()) live(g, watz);
        g.pose().popPose();
    }

    private static void live(GuiGraphics g, WatzMachine watz) {
        int heat = watz.readout(WatzMachine.HEAT), flux = watz.readout(WatzMachine.FLUX), steam = watz.readout(WatzMachine.STEAM);
        int warn = watz.readout(WatzMachine.WARN), danger = watz.readout(WatzMachine.DANGER), mud = watz.readout(WatzMachine.MUD),
                setting = watz.readout(WatzMachine.SETTING), pump = watz.readout(WatzMachine.PUMP);
        int[] heats = watz.heats();
        int here = watz.readout(WatzMachine.PLACE) - 1;
        int high = heats.length == 0 ? DRUM : Math.min(DRUM, 8 * DRUM / Math.max(8, heats.length));
        int pumpTop = DRUMS_BOTTOM - high * Math.max(1, heats.length) - PUMP_HEIGHT;

        frame(g, STACK_X, 6, STACK_WIDTH, SUMP_Y + SUMP_HEIGHT + 3 - 6);
        for (int i = 0; i < heats.length; i++) drum(g, DRUMS_BOTTOM - (i + 1) * high, high, heats[i], warn, danger);
        g.fill(DRUM_X + 31, DRUMS_BOTTOM, DRUM_X + 39, SUMP_Y, IRON);
        sump(g, mud, watz.readout(WatzMachine.MUD_LIMIT));
        if (here >= 0 && here < heats.length) g.renderOutline(DRUM_X - 1, DRUMS_BOTTOM - (here + 1) * high - 1, DRUM_WIDTH + 2, high + 1, CREAM);
        if (setting >= 0) pipes(g, pumpTop);
        else g.renderOutline(DRUM_X + 4, pumpTop + 2, DRUM_WIDTH - 8, PUMP_HEIGHT - 4, blink() ? ALARM : BRASS_DARK);
        frame(g, PUMP_X, PUMP_Y, 82, 50);
        for (int i = 0; i < WatzMachine.PUMP_STEPS; i++) {
            int left = PUMP_X + 6 + 18 * i;
            g.fill(left, PUMP_Y + 13, left + 16, PUMP_Y + 20, PLATE);
            int lit = i < pump ? GREEN : i < setting ? BRASS_DARK : DARK;
            g.fill(left + 1, PUMP_Y + 14, left + 15, PUMP_Y + 19, lit);
        }

        dial(g, HEAT_X, HEAT_Y, HEAT_DIAL, heat / 1000F, warn / 1000F, danger / 1000F, -1);
        dial(g, FLUX_X, SMALL_Y, DIAL, flux / scale(flux), 1, -1);
        dial(g, STEAM_X, SMALL_Y, DIAL, steam / scale(steam), 1, -1);
        if (setting >= 0) rotor(g, DRUM_X + DRUM_WIDTH / 2, pumpTop + 10, pump);
        if (here >= 0 && here < heats.length) {
            int middle = DRUMS_BOTTOM - here * high - (high + 1) / 2;
            for (int i = 0; i < 5; i++) g.fill(STACK_X + 3 + i, middle - 4 + i, STACK_X + 4 + i, middle + 5 - i, CREAM);
        }

        plate(g, STACK_X + 3, 9, STACK_WIDTH - 6, Component.translatable(KEY + "stack", watz.readout(WatzMachine.PLACE), watz.readout(WatzMachine.TOTAL)), CREAM);
        for (int i = 0; i < heats.length && high >= 9; i++) {
            shadowed(g, Component.literal(heats[i] / 10 + "%"), DRUM_X + DRUM_WIDTH / 2F, DRUMS_BOTTOM - (i + 1) * high + (high - 8) / 2F, DRUM_WIDTH - 10);
        }
        if (setting < 0) write(g, Component.translatable(KEY + "lamp.no_pump"), DRUM_X + DRUM_WIDTH / 2F, pumpTop + 7, DRUM_WIDTH - 12, ALARM);
        shadowed(g, Component.translatable(KEY + "mud", mud / 10), DRUM_X + DRUM_WIDTH / 2F, SUMP_Y + 7, DRUM_WIDTH - 6);

        write(g, Component.translatable(KEY + "heat"), HEAT_X, HEAT_Y + 9, 28, FAINT);
        plate(g, HEAT_X - 26, HEAT_Y + 29, 52, Component.literal("%.1f%%".formatted(heat / 10.0)),
                heat >= danger ? ALARM : heat >= warn ? AMBER : CREAM);
        write(g, Component.translatable(KEY + "flux"), FLUX_X, SMALL_Y + 5, 17, FAINT);
        write(g, Component.translatable(KEY + "steam"), STEAM_X, SMALL_Y + 5, 17, FAINT);
        plate(g, FLUX_X - 19, SMALL_Y + 21, 38, Component.literal(Integer.toString(flux)), CREAM);
        plate(g, STEAM_X - 19, SMALL_Y + 21, 38, Component.literal(Integer.toString(steam)), DIGITS);

        lamps(g, watz);
        write(g, Component.translatable(KEY + "pump"), PUMP_X + 41, PUMP_Y + 3, 76, CREAM);
        write(g, setting < 0 ? Component.translatable(KEY + "lamp.no_pump") : Component.literal(100 * pump / WatzMachine.PUMP_STEPS + "% / " +
                100 * setting / WatzMachine.PUMP_STEPS + "%"), PUMP_X + 41, PUMP_Y + 22, 76, CREAM);
        plate(g, STACK_X, MESSAGE_Y, WIDTH - 2 * STACK_X, message(watz), messageColour(watz));
    }

    /** What the operator should do now. */
    public static Component message(WatzMachine watz) {
        int alert = watz.readout(WatzMachine.ALERT);
        if (alert != WatzMachine.FINE) return Component.translatable("wfcore.reactor.watz.gui.alert" + alert);
        return Component.translatable(KEY + "state." + state(watz));
    }

    private static String state(WatzMachine watz) {
        if (!watz.isWorkingEnabled()) return "stopped";
        if (watz.readout(WatzMachine.SETTING) == 0) return "pump_off";
        return watz.readout(WatzMachine.COUNT) == 0 ? "empty" : "running";
    }

    private static int messageColour(WatzMachine watz) {
        int alert = watz.readout(WatzMachine.ALERT);
        if (alert >= WatzMachine.HOT) return ALARM;
        if (alert != WatzMachine.FINE) return AMBER;
        return state(watz).equals("running") ? GREEN : DULL;
    }

    private static void lamps(GuiGraphics g, WatzMachine watz) {
        int alert = watz.readout(WatzMachine.ALERT), setting = watz.readout(WatzMachine.SETTING), hottest = 0;
        for (int heat : watz.heats()) hottest = Math.max(hottest, heat);
        boolean synced = watz.readout(WatzMachine.TOTAL) > 0;
        String[] keys = { "no_pump", "tall", "pump_off", "no_water", "mud", "hot", "danger", "scram" };
        int[] lit = {
                synced && setting < 0 ? AMBER : 0,
                synced && watz.readout(WatzMachine.TOTAL) > watz.readout(WatzMachine.ROWS) ? AMBER : 0,
                synced && (setting == 0 || alert == WatzMachine.PUMP_STOPPED) ? AMBER : 0,
                watz.readout(WatzMachine.STARVED) > 0 ? ALARM : 0,
                synced && watz.readout(WatzMachine.MUD) >= watz.readout(WatzMachine.MUD_LIMIT) ? AMBER : 0,
                synced && hottest >= watz.readout(WatzMachine.WARN) ? AMBER : 0,
                synced && hottest >= watz.readout(WatzMachine.DANGER) ? ALARM : 0,
                watz.isWorkingEnabled() ? 0 : AMBER };
        for (int i = 0; i < keys.length; i++) {
            int left = LAMP_X + i % 2 * LAMP_STEP_X, top = LAMP_Y + i / 2 * LAMP_STEP_Y;
            boolean on = lit[i] != 0 && (lit[i] != ALARM || blink());
            g.fill(left, top, left + LAMP_WIDTH, top + 12, PLATE);
            g.fill(left + 1, top + 1, left + LAMP_WIDTH - 1, top + 11, on ? lit[i] : WELL);
            write(g, Component.translatable(KEY + "lamp." + keys[i]), left + LAMP_WIDTH / 2F, top + 2, LAMP_WIDTH - 3, on ? PLATE : STEEL);
        }
    }

    /** One segment of the stack: flange, heat bar with the warning and alarm marks. */
    private static void drum(GuiGraphics g, int top, int high, int heat, int warn, int danger) {
        bevel(g, DRUM_X, top, DRUM_WIDTH, high - 1, IRON, STEEL, PLATE);
        int left = DRUM_X + 3, wide = DRUM_WIDTH - 6, upper = top + 2, lower = top + high - 3;
        g.fill(left, upper, left + wide, lower, PLATE);
        g.fill(left, upper, left + Math.round(wide * Math.min(1, heat / 1000F)), lower, heatColour(heat, warn, danger));
        g.fill(left + wide * warn / 1000, upper, left + wide * warn / 1000 + 1, lower, AMBER);
        g.fill(left + wide * danger / 1000, upper, left + wide * danger / 1000 + 1, lower, ALARM);
    }

    private static int heatColour(int heat, int warn, int danger) {
        if (heat >= danger) return blink() ? ALARM : 0xFF8C1D16;
        if (heat >= warn) return 0xFFD9901F;
        return FastColor.ARGB32.lerp(heat / (float) Math.max(1, warn), COOL, WARM);
    }

    private static void sump(GuiGraphics g, int mud, int limit) {
        bevel(g, DRUM_X, SUMP_Y, DRUM_WIDTH, SUMP_HEIGHT, PLATE, SHADE, STEEL);
        int bottom = SUMP_Y + SUMP_HEIGHT - 2, room = SUMP_HEIGHT - 4;
        g.fill(DRUM_X + 2, bottom - Math.round(room * Math.min(1, mud / 1000F)), DRUM_X + DRUM_WIDTH - 2, bottom, SLUDGE);
        int mark = bottom - room * limit / 1000;
        g.fill(DRUM_X + 2, mark, DRUM_X + 8, mark + 1, AMBER);
        g.fill(DRUM_X + DRUM_WIDTH - 8, mark, DRUM_X + DRUM_WIDTH - 2, mark + 1, AMBER);
    }

    private static void pipes(GuiGraphics g, int top) {
        bevel(g, DRUM_X + 4, top + 7, DRUM_WIDTH - 8, 6, IRON, STEEL, PLATE);
        bevel(g, DRUM_X + 2, top + 5, 4, 10, BRASS, CREAM, BRASS_DARK);
        bevel(g, DRUM_X + DRUM_WIDTH - 6, top + 5, 4, 10, BRASS, CREAM, BRASS_DARK);
        g.fill(DRUM_X + 31, top + 16, DRUM_X + 39, top + PUMP_HEIGHT, IRON);
    }

    private static void rotor(GuiGraphics g, int x, int y, int speed) {
        int frame = (int) (speed * (System.currentTimeMillis() % 2400) * 18 / 2400 % 6);
        blit(g, SHEET, x - 11, y - 11, 320 + 24 * frame, speed > 0 ? 64 : 40, 24, 24);
    }

    public static void socket(GuiGraphics g, int x, int y) {
        g.fill(x + 4, y, x + 14, y + 18, BRASS_DARK);
        g.fill(x + 2, y + 1, x + 16, y + 17, BRASS_DARK);
        g.fill(x + 1, y + 2, x + 17, y + 16, BRASS_DARK);
        g.fill(x, y + 4, x + 18, y + 14, BRASS_DARK);
        g.fill(x + 4, y + 1, x + 14, y + 17, WELL);
        g.fill(x + 2, y + 2, x + 16, y + 16, WELL);
        g.fill(x + 1, y + 4, x + 17, y + 14, WELL);
    }

    public static void scram(GuiGraphics g, int x, int y, boolean armed, boolean hovered) {
        blit(g, SHEET, x, y, 320 + (armed ? 0 : 2 * SCRAM) + (hovered ? SCRAM : 0), 0, SCRAM, SCRAM);
        write(g, Component.translatable(KEY + (armed ? "scram" : "start")), x + SCRAM / 2F, y + SCRAM / 2F - (armed ? 5 : 4), 26, 0xFFFFFFFF);
    }

    private static void frame(GuiGraphics g, int x, int y, int w, int h) {
        bevel(g, x, y, w, h, WELL, DARK, BRIGHT);
        g.renderOutline(x + 1, y + 1, w - 2, h - 2, BRASS_DARK);
    }

    private static void shadowed(GuiGraphics g, Component text, float centre, float y, int room) {
        write(g, text, centre + 1, y + 1, room, PLATE);
        write(g, text, centre, y, room, CREAM);
    }

    private static boolean blink() {
        return System.currentTimeMillis() % 1000 < 650;
    }

    /** End of a dial that shows {@code value}: the next power of ten from 100. */
    private static float scale(int value) {
        float end = 100;
        while (end < value) end *= 10;
        return end;
    }
}
