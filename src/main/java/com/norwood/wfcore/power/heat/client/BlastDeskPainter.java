package com.norwood.wfcore.power.heat.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;

import com.norwood.wfcore.power.heat.LargeBlastFurnaceMachine;
import com.norwood.wfcore.reactor.client.DeskPaint;

import java.util.Locale;

import static com.norwood.wfcore.power.heat.BedDesk.*;
import static com.norwood.wfcore.power.heat.BoilerDesk.*;
import static com.norwood.wfcore.power.heat.LargeBlastFurnaceMachine.*;
import static com.norwood.wfcore.power.heat.client.AlloyerDeskPainter.LOOK;
import static com.norwood.wfcore.power.heat.client.HeatPaint.*;
import static com.norwood.wfcore.reactor.client.DeskPaint.AMBER;
import static com.norwood.wfcore.reactor.client.DeskPaint.CREAM;
import static com.norwood.wfcore.reactor.client.DeskPaint.GREEN;
import static com.norwood.wfcore.reactor.client.DeskPaint.PLATE;
import static com.norwood.wfcore.reactor.client.DeskPaint.write;

/** Paint of the blast furnace's desk. */
public final class BlastDeskPainter {

    private static final int BRICK = 0xFF8A5A40, LIGHT = 0xFFA87456, DARK = 0xFF5C3828, IRON = 0xFF6E7074, STEEL = 0xFFB8BCC4, FLOOR = FIRE_Y + FIRE_HEIGHT - 4;

    private BlastDeskPainter() {}

    public static void paint(GuiGraphics g, int x, int y, LargeBlastFurnaceMachine furnace) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.blit(LOOK.sheet(), 0, 0, 0, 0, WIDTH, HEIGHT);
        if (furnace.isFormed()) live(g, furnace);
        g.pose().popPose();
    }

    private static void live(GuiGraphics g, LargeBlastFurnaceMachine furnace) {
        float partial = partialTick(), done = furnace.needles.at(DONE, partial);
        int state = furnace.readout(STATE), left = furnace.readout(LEFT);
        int celsius = furnace.readout(CELSIUS + 1), from = furnace.readout(FROM), to = furnace.readout(TO), coldest = celsius, hottest = celsius;
        for (int stack = 0; stack < 3; stack++) {
            if (furnace.readout(HEARTH + stack) < BURNING) continue;
            coldest = Math.min(coldest, furnace.readout(CELSIUS + stack));
            hottest = Math.max(hottest, furnace.readout(CELSIUS + stack));
        }
        boolean melting = state == SMELTING, warming = state == WARMING;
        thermometer(g, LOOK, celsius, from, to);
        needle(g, LOOK, PRESSURE_X, BIG_Y, BIG, furnace.needles.at(HEAT_DIAL, partial));
        needle(g, LOOK, HEAT_X, HEAT_Y, SMALL, furnace.needles.at(RATE, partial));
        glass(g, furnace.needles.at(OUT, partial), STEEL);
        for (int stack = 0; stack < 3; stack++) stack(g, stack, furnace.readout(HEARTH + stack), furnace.needles.at(GLOW + stack, partial));

        write(g, label("heat"), PRESSURE_X, PLATE_Y + 3, 54, CREAM);
        write(g, label("blast.stacks"), STEAM_X, PLATE_Y + 3, 66, CREAM);
        write(g, Component.literal(String.format(Locale.ROOT, "x%.1f", furnace.readout(SPEED) / 100F)), HEAT_X, 52, 46, 0xFFFFFFFF);
        write(g, label("heat.slag"), HEAT_X, 62, 46, 0xFFFFFFFF);

        DeskPaint.bevel(g, FIRE_X, TURN_Y, FIRE_WIDTH, TURN_HEIGHT, PLATE, 0xFF120D0B, 0xFFB98A4A);
        g.fill(FIRE_X + 1, TURN_Y + 1, FIRE_X + 1 + Math.round((FIRE_WIDTH - 2) * done), TURN_Y + TURN_HEIGHT - 1, 0xFFB5521C);
        write(g, left > 0 ? label("alloyer.left", left) : Component.literal("-"), FIRE_X + FIRE_WIDTH / 2F, TURN_Y + 3, FIRE_WIDTH - 6, 0xFFFFFFFF);

        lamp(g, 0, "heat.lamp.cold", state == NO_BED || state == COLD || warming || melting && coldest < from ? AMBER : 0);
        lamp(g, 1, "heat.lamp.hot", melting && to > 0 && hottest > to ? AMBER : 0);
        lamp(g, 2, state == FULL ? "blast.lamp.full" : "blast.lamp.empty", state == FULL || state == EMPTY ? AMBER : 0);
        write(g, melting ? work("blast.state.0", to > 0 && hottest > to ? hottest : coldest, from, to, furnace.readout(LOST)) : label("blast.state." + state), WIDTH / 2F, MESSAGE_Y + 3,
                WIDTH - 32, melting && coldest >= from && (to == 0 || hottest <= to) ? GREEN : state == OFF ? DeskPaint.DULL : AMBER);
    }

    /** One stack from the front, bed below it. */
    private static void stack(GuiGraphics g, int stack, int hearth, float hot) {
        int middle = FIRE_X + 13 + 24 * stack, body = stack == 1 ? 26 : 20, chimney = stack == 1 ? 18 : 12, base = FLOOR - 8, top = base - body;
        if (hearth == ABSENT) {
            for (int at = middle - 9; at < middle + 9; at += 4) {
                g.fill(at, base - 1, at + 2, base, 0xFF4A4440);
                g.fill(at, base - 20, at + 2, base - 19, 0xFF4A4440);
            }
            return;
        }
        if (hearth != BEDLESS) DeskPaint.bevel(g, middle - 10, base + 1, 20, 7, FastColor.ARGB32.lerp(hearth >= READY ? 0.5F : 0, 0xFF55524F, 0xFFC0401C), 0x60FFFFFF, 0x60000000);
        DeskPaint.bevel(g, middle - 9, top, 18, body, BRICK, LIGHT, DARK);
        DeskPaint.bevel(g, middle - 5, top - chimney, 10, chimney, BRICK, LIGHT, DARK);
        for (int y = top + 4; y < base - 1; y += 4) g.fill(middle - 8, y, middle + 8, y + 1, 0x40000000);
        for (int y : new int[] { top + 1, base - 14 }) g.fill(middle - 10, y, middle + 10, y + 2, IRON);
        g.fill(middle - 6, top - chimney + 1, middle + 6, top - chimney + 3, IRON);
        g.fill(middle - 5, base - 11, middle + 5, base - 2, IRON);
        float flicker = 0.8F + 0.2F * (float) Math.sin(System.currentTimeMillis() % 100_000 / 110.0 + 2 * stack);
        g.fill(middle - 4, base - 10, middle + 4, base - 3, hot > 0 ? FastColor.ARGB32.lerp(flicker, 0xFF17100E, heat(hot)) : 0xFF17100E);
        for (int puff = 0; puff < 3 && hot > 0.5F; puff++) {
            int rise = (int) ((System.currentTimeMillis() / 90 + 5 * puff + 3 * stack) % 15), y = top - chimney - rise;
            if (y > FIRE_Y + 3) g.fill(middle - 2 + rise / 4, y, middle + 1 + rise / 4, y + 2, (150 - 9 * rise) << 24 | 0x9A9490);
        }
    }

    /** Painted at the button's own corner. */
    public static void power(GuiGraphics g, int x, int y, LargeBlastFurnaceMachine furnace, boolean hovered) {
        HeatPaint.power(g, x, y, LOOK, furnace, furnace.needles.at(SWITCH, partialTick()), hovered);
    }
}
