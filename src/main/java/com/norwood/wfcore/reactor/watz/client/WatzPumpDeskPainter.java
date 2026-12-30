package com.norwood.wfcore.reactor.watz.client;

import com.norwood.wfcore.reactor.watz.WatzMachine;
import com.norwood.wfcore.reactor.watz.WatzPumpMachine;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import static com.norwood.wfcore.reactor.client.DeskPaint.*;
import static com.norwood.wfcore.reactor.watz.WatzPumpDesk.*;

/** Paint of {@link com.norwood.wfcore.reactor.watz.WatzPumpDesk}. */
public final class WatzPumpDeskPainter {

    private static final String KEY = "wfcore.reactor.watz_pump.desk.", STACK = "wfcore.reactor.watz.";
    private static final int DARK = 0xFF2E3943, BRASS_DARK = 0xFF7A6232, WHEEL = 72, FRAMES = 6, WHEEL_V = 176, DIAL = 26;
    private static final ResourceLocation SHEET = sheet("watz_pump");

    private WatzPumpDeskPainter() {}

    public static void paint(GuiGraphics g, int x, int y, WatzPumpMachine pump) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        blit(g, SHEET, 0, 0, 0, 0, WIDTH, HEIGHT);
        if (pump.isFormed()) live(g, pump);
        g.pose().popPose();
    }

    private static void live(GuiGraphics g, WatzPumpMachine pump) {
        int setting = pump.getSetting(), now = pump.isTurning() ? setting : 0, steam = pump.readout(WatzPumpMachine.STEAM), heat = pump.readout(WatzPumpMachine.HEAT);
        int warn = pump.readout(WatzPumpMachine.WARN), danger = pump.readout(WatzPumpMachine.DANGER), segments = pump.readout(WatzPumpMachine.SEGMENTS);
        int frame = (int) (now * (System.currentTimeMillis() % 2400) * 18 / 2400 % FRAMES);
        blit(g, SHEET, WHEEL_X - WHEEL / 2, WHEEL_Y - WHEEL / 2, WHEEL * frame, WHEEL_V, WHEEL, WHEEL);
        for (int i = 0; i < WatzMachine.PUMP_STEPS; i++) {
            int left = LEFT + 3 + 24 * i;
            g.fill(left, SPEED_Y, left + 22, SPEED_Y + 9, PLATE);
            g.fill(left + 1, SPEED_Y + 1, left + 21, SPEED_Y + 8, i < now ? GREEN : i < setting ? BRASS_DARK : DARK);
        }
        write(g, Component.translatable(KEY + "speed", 100 * setting / WatzMachine.PUMP_STEPS), LEFT + LEFT_WIDTH / 2F, SPEED_Y + 12, LEFT_WIDTH - 6, CREAM);
        plate(g, LEFT, STACK_Y, LEFT_WIDTH, segments == 0 ? Component.translatable(KEY + "no_stack") : Component.translatable(KEY + "stack", segments),
                segments == 0 ? ALARM : CREAM);

        float end = 100;
        for (int i = 0; end < steam; i++) end *= i % 3 == 1 ? 2.5F : 2;
        dial(g, STEAM_X, DIAL_Y, DIAL, steam / end, 1, -1);
        dial(g, HEAT_X, DIAL_Y, DIAL, heat / 1000F, segments == 0 ? 1 : warn / 1000F, segments == 0 ? 1 : danger / 1000F, -1);
        write(g, Component.translatable(STACK + "desk.steam"), STEAM_X, DIAL_Y + 9, 28, FAINT);
        write(g, Component.translatable(STACK + "desk.heat"), HEAT_X, DIAL_Y + 9, 28, FAINT);
        plate(g, STEAM_X - 26, DIAL_Y + 29, 52, Component.literal(steam + " mB/t"), DIGITS);
        plate(g, HEAT_X - 26, DIAL_Y + 29, 52, Component.literal("%.1f%%".formatted(heat / 10.0)),
                segments == 0 ? DULL : heat >= danger ? ALARM : heat >= warn ? AMBER : CREAM);

        String[] keys = { "no_stack", "off", "stopped", "no_water", "tall", "hot" };
        boolean stands = segments > 0;
        int[] lit = {
                stands ? 0 : ALARM,
                setting == 0 || !pump.isWorkingEnabled() ? AMBER : 0,
                stands && pump.readout(WatzPumpMachine.RUNS) == 0 ? AMBER : 0,
                pump.readout(WatzPumpMachine.STARVED) > 0 ? ALARM : 0,
                pump.readout(WatzPumpMachine.ALERT) == WatzMachine.TOO_TALL ? AMBER : 0,
                stands && heat >= warn ? heat >= danger ? ALARM : AMBER : 0 };
        for (int i = 0; i < keys.length; i++) {
            lamp(g, LAMP_X + LAMP_STEP_X * (i % 2), LAMP_Y + LAMP_STEP_Y * (i / 2), LAMP_WIDTH, Component.translatable(KEY + "lamp." + keys[i]), lit[i]);
        }
        plate(g, LEFT, MESSAGE_Y, WIDTH - 2 * LEFT, message(pump), colour(pump));
    }

    /** What stops it, or that nothing does. */
    public static Component message(WatzPumpMachine pump) {
        int alert = pump.readout(WatzPumpMachine.ALERT);
        if (pump.readout(WatzPumpMachine.SEGMENTS) == 0) return Component.translatable(KEY + "state.no_stack");
        if (alert == WatzMachine.TOO_TALL || alert >= WatzMachine.NOT_COOLED) return Component.translatable(STACK + "gui.alert" + alert);
        if (!pump.isWorkingEnabled()) return Component.translatable(KEY + "state.off");
        if (pump.getSetting() == 0) return Component.translatable(STACK + "desk.state.pump_off");
        return Component.translatable(KEY + (pump.readout(WatzPumpMachine.RUNS) == 0 ? "state.stopped" : pump.isTurning() ? "state.running" : "state.off"));
    }

    private static int colour(WatzPumpMachine pump) {
        int alert = pump.readout(WatzPumpMachine.ALERT);
        if (pump.readout(WatzPumpMachine.SEGMENTS) == 0 || alert >= WatzMachine.HOT || alert == WatzMachine.NOT_COOLED) return ALARM;
        return pump.isTurning() && alert == WatzMachine.FINE ? GREEN : AMBER;
    }
}
