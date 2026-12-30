package com.norwood.wfcore.power.heat.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.world.level.material.Fluid;

import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

import com.norwood.wfcore.power.heat.PrimitiveAlloyerMachine;
import com.norwood.wfcore.reactor.client.DeskPaint;

import static com.norwood.wfcore.power.heat.BedDesk.*;
import static com.norwood.wfcore.power.heat.BoilerDesk.*;
import static com.norwood.wfcore.power.heat.client.HeatPaint.*;
import static com.norwood.wfcore.reactor.client.DeskPaint.AMBER;
import static com.norwood.wfcore.reactor.client.DeskPaint.CREAM;
import static com.norwood.wfcore.reactor.client.DeskPaint.GREEN;
import static com.norwood.wfcore.reactor.client.DeskPaint.PLATE;
import static com.norwood.wfcore.reactor.client.DeskPaint.write;

/** Paint of the primitive alloyer's desk. */
public final class AlloyerDeskPainter {

    static final Look LOOK = new Look("bed_alloyer", 0xFF3A2614, 0xFFA3241A, 0xFF624E26, PLATE);
    private static final int POT_X = FIRE_X + 13, POT_Y = FIRE_Y + 7, POT_WIDTH = 48, POT_HEIGHT = 38, WALL = 5, BRICK = 0xFF8A5A40, HOOP = 0xFFC98F45, STEPS = 12;

    private AlloyerDeskPainter() {}

    public static void paint(GuiGraphics g, int x, int y, PrimitiveAlloyerMachine alloyer) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.blit(LOOK.sheet(), 0, 0, 0, 0, WIDTH, HEIGHT);
        if (alloyer.isFormed()) live(g, alloyer);
        g.pose().popPose();
    }

    private static void live(GuiGraphics g, PrimitiveAlloyerMachine alloyer) {
        float partial = partialTick(), hot = alloyer.needles.at(PrimitiveAlloyerMachine.GLOW, partial), melt = alloyer.needles.at(PrimitiveAlloyerMachine.MELT, partial);
        int state = alloyer.readout(PrimitiveAlloyerMachine.STATE), left = alloyer.readout(PrimitiveAlloyerMachine.LEFT);
        Fluid metal = alloyer.metal();
        int colour = metal == null ? 0xFF2A2624 : 0xFF000000 | IClientFluidTypeExtensions.of(metal).getTintColor();
        int celsius = alloyer.readout(PrimitiveAlloyerMachine.CELSIUS), from = alloyer.readout(PrimitiveAlloyerMachine.FROM), to = alloyer.readout(PrimitiveAlloyerMachine.TO);
        boolean melting = state == PrimitiveAlloyerMachine.MELTING, warming = state == PrimitiveAlloyerMachine.WARMING;
        thermometer(g, LOOK, celsius, from, to);
        needle(g, LOOK, PRESSURE_X, BIG_Y, BIG, alloyer.needles.at(PrimitiveAlloyerMachine.HEAT_DIAL, partial));
        needle(g, LOOK, HEAT_X, HEAT_Y, SMALL, alloyer.needles.at(PrimitiveAlloyerMachine.SPEED, partial));
        glass(g, alloyer.needles.at(PrimitiveAlloyerMachine.OUT, partial), colour);
        pot(g, metal == null ? 0 : melt, FastColor.ARGB32.lerp(Math.min(1, 0.35F + 1.6F * hot), 0xFF1A1614, colour), hot);

        write(g, label("heat"), PRESSURE_X, PLATE_Y + 3, 54, CREAM);
        write(g, metal == null ? label("alloyer.empty") : metal.getFluidType().getDescription(), STEAM_X, PLATE_Y + 3, 66, CREAM);
        write(g, Component.literal(alloyer.speedPercent() + "%"), HEAT_X, 52, 46, 0xFFFFFFFF);
        write(g, label("heat.slag"), HEAT_X, 62, 46, 0xFFFFFFFF);

        g.fill(FIRE_X, STEPS_Y + 3, FIRE_X + FIRE_WIDTH, STEPS_Y + 17, PLATE);
        for (int i = 0; i < STEPS; i++) {
            int x = FIRE_X + 2 + 6 * i - i / 6, lit = i < Math.round(STEPS * melt) ? FastColor.ARGB32.lerp(i / (float) STEPS, 0xFFE8A030, 0xFFE0401C) : 0xFF3A3C3E;
            DeskPaint.bevel(g, x, STEPS_Y + 5, 5, 10, lit, 0x60FFFFFF, 0x50000000);
        }
        write(g, left > 0 ? label("alloyer.left", left) : Component.literal("-"), FIRE_X + FIRE_WIDTH / 2F, TURN_Y + 1, FIRE_WIDTH, 0xFFFFFFFF);

        lamp(g, 0, "heat.lamp.cold", state == PrimitiveAlloyerMachine.NO_BED || state == PrimitiveAlloyerMachine.COLD || warming || melting && celsius < from ? AMBER : 0);
        lamp(g, 1, "heat.lamp.hot", melting && to > 0 && celsius > to ? AMBER : 0);
        lamp(g, 2, state == PrimitiveAlloyerMachine.FULL ? "alloyer.lamp.full" : "alloyer.lamp.empty", state == PrimitiveAlloyerMachine.FULL || state == PrimitiveAlloyerMachine.EMPTY ? AMBER : 0);
        write(g, melting ? work("alloyer.state.0", celsius, from, to, alloyer.readout(PrimitiveAlloyerMachine.LOST)) : label("alloyer.state." + state), WIDTH / 2F, MESSAGE_Y + 3, WIDTH - 32,
                melting && celsius >= from && (to == 0 || celsius <= to) ? GREEN : state == PrimitiveAlloyerMachine.OFF ? DeskPaint.DULL : AMBER);
    }

    /** Cut through the crucible, flames licking its floor. */
    private static void pot(GuiGraphics g, float full, int melt, float hot) {
        int right = POT_X + POT_WIDTH, bottom = POT_Y + POT_HEIGHT, floor = FIRE_Y + FIRE_HEIGHT - 3;
        float time = System.currentTimeMillis() / 90 % 100_000;
        for (int at = POT_X + 2; at < right - 2 && hot > 0.05F; at += 2) {
            float lick = 0.6F + 0.25F * (float) Math.sin(at * 0.55F + time * 0.9F) + 0.15F * (float) Math.sin(at * 1.31F - time * 1.7F);
            int high = 2 * Math.round((floor - bottom) * hot * lick / 2);
            g.fill(at, floor - high, at + 2, floor, 0xFFF07A1C);
            g.fill(at, floor - high / 2, at + 2, floor, 0xFFFFD24A);
        }
        g.fill(POT_X, POT_Y, POT_X + WALL, bottom, BRICK);
        g.fill(right - WALL, POT_Y, right, bottom, BRICK);
        g.fill(POT_X, bottom - WALL, right, bottom, FastColor.ARGB32.lerp(0.7F * hot, BRICK, 0xFFE0501C));
        for (int y = POT_Y + 4; y < bottom - 3; y += 8) {
            g.fill(POT_X, y, POT_X + WALL, y + 1, 0xFF5C3828);
            g.fill(right - WALL, y + 4, right, y + 5, 0xFF5C3828);
        }
        for (int y : new int[] { POT_Y - 2, POT_Y + 16, bottom - 8 }) {
            DeskPaint.bevel(g, POT_X - 2, y, WALL + 1, 4, HOOP, 0xFFF0C886, 0xFF7A5426);
            DeskPaint.bevel(g, right - WALL + 1, y, WALL + 1, 4, HOOP, 0xFFF0C886, 0xFF7A5426);
        }
        if (full <= 0 && hot <= 0.05F) return;
        int top = bottom - WALL - 4 - Math.round((POT_HEIGHT - WALL - 10) * full);
        g.fill(POT_X + WALL, top, right - WALL, bottom - WALL, melt);
        for (int at = POT_X + WALL; at < right - WALL; at += 2) {
            int wave = hot > 0.5F && Math.sin(at * 0.7F + time * 0.25F) > 0.2 ? 1 : 0;
            g.fill(at, top - wave, at + 2, top + 1, FastColor.ARGB32.lerp(0.45F * hot, melt, 0xFFFFFFC0));
        }
    }

    /** Painted at the button's own corner. */
    public static void power(GuiGraphics g, int x, int y, PrimitiveAlloyerMachine alloyer, boolean hovered) {
        HeatPaint.power(g, x, y, LOOK, alloyer, alloyer.needles.at(PrimitiveAlloyerMachine.SWITCH, partialTick()), hovered);
    }
}
