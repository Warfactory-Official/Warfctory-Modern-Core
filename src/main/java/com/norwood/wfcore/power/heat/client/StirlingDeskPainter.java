package com.norwood.wfcore.power.heat.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import com.norwood.wfcore.power.heat.StirlingDesk;
import com.norwood.wfcore.power.heat.StirlingMachine;
import com.norwood.wfcore.reactor.client.DeskPaint;

import static com.norwood.wfcore.power.heat.BoilerDesk.*;
import static com.norwood.wfcore.power.heat.StirlingDesk.*;
import static com.norwood.wfcore.power.heat.client.HeatPaint.*;
import static com.norwood.wfcore.reactor.client.DeskPaint.ALARM;
import static com.norwood.wfcore.reactor.client.DeskPaint.AMBER;
import static com.norwood.wfcore.reactor.client.DeskPaint.CREAM;
import static com.norwood.wfcore.reactor.client.DeskPaint.GREEN;
import static com.norwood.wfcore.reactor.client.DeskPaint.INK;
import static com.norwood.wfcore.reactor.client.DeskPaint.PLATE;
import static com.norwood.wfcore.reactor.client.DeskPaint.TARGET;
import static com.norwood.wfcore.reactor.client.DeskPaint.ray;
import static com.norwood.wfcore.reactor.client.DeskPaint.write;

/** Paint of {@link StirlingDesk}. */
public final class StirlingDeskPainter {

    private static final Look LOOK = new Look("stirling", 0xFF3A2614, 0xFFA3241A, 0xFF624E26, PLATE);
    private static final int WHEEL_U = 160, SIGN = 8, HEAT = 0xFFE07A2C;

    private StirlingDeskPainter() {}

    public static void paint(GuiGraphics g, int x, int y, StirlingMachine engine) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.blit(LOOK.sheet(), 0, 0, 0, 0, WIDTH, HEIGHT);
        if (engine.isFormed()) live(g, engine);
        g.pose().popPose();
    }

    private static void live(GuiGraphics g, StirlingMachine engine) {
        float partial = partialTick();
        int state = engine.readout(StirlingMachine.STATE), limit = engine.readout(StirlingMachine.LIMIT);
        if (state != StirlingMachine.NO_PLUNGER) {
            for (int at = limit; at <= DIAL; at += 8) {
                float angle = turn(at / DIAL);
                ray(g, PRESSURE_X, BIG_Y, Mth.cos(angle), Mth.sin(angle), BIG - 11, BIG - 6, true, INK);
            }
        }
        write(g, Component.literal(engine.readout(StirlingMachine.CELSIUS) + "°"), PRESSURE_X + 0.5F, BIG_Y + 16, 30, LOOK.ink());
        needle(g, LOOK, PRESSURE_X, BIG_Y, BIG, engine.needles.at(StirlingMachine.HEAT_DIAL, partial));
        float mark = turn(engine.pressure() / (float) StirlingMachine.MOST_BAR);
        ray(g, STEAM_X, BIG_Y, Mth.cos(mark), Mth.sin(mark), BIG - 11, BIG - 5, true, TARGET);
        write(g, Component.literal(tenths(engine.readout(StirlingMachine.BAR))), STEAM_X + 0.5F, BIG_Y + 16, 30, LOOK.ink());
        needle(g, LOOK, STEAM_X, BIG_Y, BIG, engine.needles.at(StirlingMachine.BAR_DIAL, partial));
        needle(g, LOOK, HEAT_X, HEAT_Y, SMALL, engine.needles.at(StirlingMachine.POWER_DIAL, partial));
        glass(g, engine.needles.at(StirlingMachine.SHARE_GLASS, partial), HEAT);

        write(g, label("stirling.hot_end"), PRESSURE_X, PLATE_Y + 3, 54, state == StirlingMachine.TOO_HOT ? ALARM : CREAM);
        write(g, label("stirling.bar", engine.pressure()), STEAM_X, PLATE_Y + 3, 54, CREAM);
        write(g, label("stirling.eu", tenths(engine.readout(StirlingMachine.OUTPUT))), HEAT_X, 51, 46, 0xFFFFFFFF);
        write(g, Component.literal(engine.readout(StirlingMachine.SHARE) / 10 + "%"), HEAT_X, 80, 44, 0xFFFFFFFF);

        lamp(g, 0, "lamp.heat", state == StirlingMachine.NO_BED || state == StirlingMachine.COLD ? AMBER : 0);
        lamp(g, 1, "heat.lamp.hot", state == StirlingMachine.TOO_HOT ? ALARM : 0);
        lamp(g, 2, "stirling.lamp.starved", state == StirlingMachine.STARVED ? AMBER : 0);
        write(g, state == StirlingMachine.TOO_HOT ? label("stirling.state.6", engine.readout(StirlingMachine.LEFT)) : label("stirling.state." + state),
                WIDTH / 2F, MESSAGE_Y + 3, WIDTH - 32, switch (state) {
                    case StirlingMachine.RUNNING -> GREEN;
                    case StirlingMachine.OFF -> DeskPaint.DULL;
                    case StirlingMachine.TOO_HOT -> ALARM;
                    default -> AMBER;
                });
    }

    private static float turn(float share) {
        return (0.75F + 1.5F * share) * Mth.PI;
    }

    /** Painted at the button's own corner. */
    public static void power(GuiGraphics g, int x, int y, StirlingMachine engine, boolean hovered) {
        HeatPaint.power(g, x, y, LOOK, engine, engine.needles.at(StirlingMachine.SWITCH, partialTick()), hovered);
    }

    /** Left ({@code by} -1) or right half of the handwheel with its sign. */
    public static void half(GuiGraphics g, int x, int y, StirlingMachine engine, int by, boolean hovered) {
        int half = CONTROL / 2, frame = Math.round(engine.needles.at(StirlingMachine.BAR_DIAL, partialTick()) * 24) & 1;
        boolean less = by < 0;
        g.blit(LOOK.sheet(), less ? x + SIGN : x, y, WHEEL_U + CONTROL * frame + (less ? 0 : half), HEIGHT + (hovered ? CONTROL : 0), half, CONTROL);
        write(g, Component.literal(less ? "-" : "+"), less ? x + 3 : x + half + 4, y + 16, 8, hovered ? GREEN : 0xFFFFFFFF);
    }
}
