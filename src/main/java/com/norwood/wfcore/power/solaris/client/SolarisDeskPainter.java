package com.norwood.wfcore.power.solaris.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

import com.norwood.wfcore.power.heat.client.HeatPaint;
import com.norwood.wfcore.power.solaris.Sun;
import com.norwood.wfcore.power.solaris.SolarisMachine;
import com.norwood.wfcore.reactor.client.DeskPaint;

import static com.norwood.wfcore.power.heat.BedDesk.*;
import static com.norwood.wfcore.power.heat.BoilerDesk.*;
import static com.norwood.wfcore.power.heat.client.HeatPaint.*;
import static com.norwood.wfcore.power.solaris.SolarisDesk.tenths;
import static com.norwood.wfcore.power.solaris.SolarisDesk.text;
import static com.norwood.wfcore.power.solaris.SolarisMachine.*;
import static com.norwood.wfcore.reactor.client.DeskPaint.*;

/** Paint of {@link com.norwood.wfcore.power.solaris.SolarisDesk}. */
public final class SolarisDeskPainter {

    private static final HeatPaint.Look LOOK = new HeatPaint.Look("bed_solaris", 0xFF1F3322, 0xFFA3241A, 0xFF46604A, PLATE);
    private static final int CASING = 0xFF76927A, SHINE = 0xFF9CB49C, SHADOW = 0xFF4E6652, GLASS_BLUE = 0xFF8FC0DA, STEEL = 0xFFD0D4DA, SAFE = 0xFF3F9A3C;

    private SolarisDeskPainter() {}

    public static void paint(GuiGraphics g, int x, int y, SolarisMachine furnace) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.blit(LOOK.sheet(), 0, 0, 0, 0, WIDTH, HEIGHT);
        if (furnace.isFormed()) live(g, furnace);
        g.pose().popPose();
    }

    public static void power(GuiGraphics g, int x, int y, SolarisMachine furnace, boolean hovered) {
        HeatPaint.power(g, x, y, LOOK, furnace, furnace.needles.at(SWITCH, partialTick()), hovered);
    }

    private static void live(GuiGraphics g, SolarisMachine furnace) {
        float partial = partialTick();
        int state = furnace.readout(STATE), lost = furnace.readout(LOST);
        boolean busy = state == SMELTING || state == SCORCHING, over = furnace.readout(SUNS) > furnace.readout(LIMIT);
        for (int i = 0; i <= 90; i++) {
            float share = i / 90F, angle = (0.75F + 1.5F * share) * Mth.PI;
            ray(g, PRESSURE_X, BIG_Y, Mth.cos(angle), Mth.sin(angle), BIG - 11, BIG - 6, true, share * SolarisMachine.DIAL <= 1 ? SAFE : 0xFFC2261C);
        }
        write(g, Component.literal(tenths(furnace.readout(SUNS))), PRESSURE_X + 0.5F, BIG_Y + 16, 30, LOOK.ink());
        needle(g, LOOK, PRESSURE_X, BIG_Y, BIG, furnace.needles.at(LIGHT_DIAL, partial));
        needle(g, LOOK, HEAT_X, HEAT_Y, SMALL, furnace.needles.at(RUNS_DIAL, partial));
        glass(g, furnace.needles.at(DONE, partial), STEEL);
        field(g, furnace, partial);
        write(g, text("light"), PRESSURE_X, PLATE_Y + 3, 54, over ? AMBER : CREAM);
        write(g, text("mirrors", furnace.readout(LIT), furnace.readout(LINKED)), STEAM_X, PLATE_Y + 3, 66, CREAM);
        write(g, Component.literal("x" + furnace.readout(RUNS) / 10), HEAT_X, 52, 46, 0xFFFFFFFF);
        write(g, text("at_once"), HEAT_X, 62, 46, 0xFFFFFFFF);
        write(g, busy ? label("alloyer.left", furnace.readout(LEFT)) : Component.literal("-"), HEAT_X, 78, 46, 0xFFFFFFFF);
        lamp(g, 0, "solaris.lamp.no_sun", furnace.readout(STRENGTH) == 0 ? AMBER : 0);
        lamp(g, 1, "solaris.lamp.too_bright", over ? AMBER : 0);
        lamp(g, 2, "solaris.lamp.no_power", state == NO_POWER ? AMBER : 0);
        Component line = state == SCORCHING ? text("state.4", Math.round(lost / 10F)) : state == SMELTING ? text("state.1", furnace.readout(BATCH)) : text("state." + state);
        write(g, line, WIDTH / 2F, MESSAGE_Y + 3, WIDTH - 32, state == SMELTING ? GREEN : state == OFF || state == EMPTY ? DeskPaint.DULL : AMBER);
    }

    /** Tower between its mirrors, sun and beams as they stand. */
    private static void field(GuiGraphics g, SolarisMachine furnace, float partial) {
        int left = FIRE_X + 2, top = FIRE_Y + 2, right = FIRE_X + FIRE_WIDTH - 2, bottom = FIRE_Y + FIRE_HEIGHT - 2, middle = FIRE_X + FIRE_WIDTH / 2, ground = bottom - 9;
        float angle = furnace.getLevel().getSunAngle(partial), day = Mth.clamp(2 * Mth.cos(angle) + 0.3F, 0, 1), light = furnace.readout(STRENGTH) / 100F;
        int sky = FastColor.ARGB32.lerp(day, 0xFF0D1020, FastColor.ARGB32.lerp(light, 0xFF6C7A86, 0xFF5E9BD0));
        g.fillGradient(left, top, right, ground, sky, FastColor.ARGB32.lerp(0.35F * day, sky, 0xFFFFFFFF));
        g.fill(left, ground, right, bottom, FastColor.ARGB32.lerp(day, 0xFF1A2418, 0xFF5E7A46));
        DeskPaint.clip(g, left, top, right, bottom);
        var sun = Sun.direction(angle);
        int sx = middle - (int) Math.round(sun.x * 30), sy = ground - 4 - (int) Math.round(sun.y * 44);
        if (sun.y > -0.1) g.fill(sx - 3, sy - 3, sx + 4, sy + 4, FastColor.ARGB32.lerp(light, 0xFFB8BCC0, 0xFFFFE890));
        int lit = furnace.readout(LIT), linked = furnace.readout(LINKED), shown = Math.min(8, (linked + 3) / 4), bright = Math.min(8, (lit + 3) / 4), tip = ground - 38;
        for (int i = 0; i < shown; i++) {
            int side = i % 2 == 0 ? -1 : 1, x = middle + side * (15 + i / 2 * 6);
            if (i < bright && light > 0) beam(g, x, ground - 4, middle + side * 3, tip, (int) (110 * light) << 24 | 0xFFE896);
            g.fill(x, ground - 3, x + 1, ground, 0xFFAE8630);
            g.fill(x - 2, ground - 4 - (side > 0 ? 1 : 0), x + 1, ground - 3 - (side > 0 ? 1 : 0), GLASS_BLUE);
            g.fill(x, ground - 4 - (side > 0 ? 0 : 1), x + 3, ground - 3 - (side > 0 ? 0 : 1), GLASS_BLUE);
        }
        bevel(g, middle - 9, ground - 5, 18, 5, CASING, SHINE, SHADOW);
        bevel(g, middle - 5, ground - 32, 10, 28, CASING, SHINE, SHADOW);
        boolean busy = furnace.readout(STATE) == SMELTING || furnace.readout(STATE) == SCORCHING;
        for (int y = ground - 30; y < ground - 7; y += 5) g.fill(middle - 2, y, middle + 2, y + 4, busy ? 0xFFF08A2C : 0xFF8A5A34);
        g.fill(middle - 3, ground - 41, middle + 3, ground - 32, FastColor.ARGB32.lerp(furnace.needles.at(GLOW, partial), 0xFF3A3432, 0xFFFFE27A));
        bevel(g, middle - 5, ground - 44, 10, 4, CASING, SHINE, SHADOW);
        g.disableScissor();
    }

    private static void beam(GuiGraphics g, int x0, int y0, int x1, int y1, int argb) {
        int steps = y0 - y1;
        for (int i = 0; i < steps; i++) {
            int x = Math.round(Mth.lerp(i / (float) steps, x0, x1));
            g.fill(x - 1, y0 - i - 1, x + 1, y0 - i, argb);
        }
    }
}
