package com.norwood.wfcore.power.greenhouse.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;

import com.norwood.wfcore.power.greenhouse.GreenhouseMachine;
import com.norwood.wfcore.power.greenhouse.TrayLoop;
import com.norwood.wfcore.power.heat.client.HeatPaint;
import com.norwood.wfcore.reactor.client.DeskPaint;

import static com.norwood.wfcore.power.greenhouse.GreenhouseDesk.text;
import static com.norwood.wfcore.power.greenhouse.GreenhouseMachine.*;
import static com.norwood.wfcore.power.heat.BedDesk.*;
import static com.norwood.wfcore.power.heat.BoilerDesk.*;
import static com.norwood.wfcore.power.heat.client.HeatPaint.*;
import static com.norwood.wfcore.reactor.client.DeskPaint.*;

/** Paint of {@link com.norwood.wfcore.power.greenhouse.GreenhouseDesk}. */
public final class GreenhouseDeskPainter {

    private static final HeatPaint.Look LOOK = new HeatPaint.Look("bed_greenhouse", 0xFF17383A, 0xFFA3241A, 0xFF4E6A68, PLATE);
    private static final int WATER_BLUE = 0xFF4A90D0, RICH = 0xFF6B4424, WORN = 0xFFC9B48C, GROWTH = 0xFF62B83C, BAR = 0xFF20241F, GOLD = 0xFFCEA43E, PINK = 0xFFF08AE4;
    private static final float WORN_OUT = 0.3F;

    private GreenhouseDeskPainter() {}

    public static void paint(GuiGraphics g, int x, int y, GreenhouseMachine tower) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.blit(LOOK.sheet(), 0, 0, 0, 0, WIDTH, HEIGHT);
        if (tower.isFormed()) live(g, tower);
        g.pose().popPose();
    }

    public static void power(GuiGraphics g, int x, int y, GreenhouseMachine tower, boolean hovered) {
        HeatPaint.power(g, x, y, LOOK, tower, tower.needles.at(SWITCH, partialTick()), hovered);
    }

    /** Slot with the crop's growth below and its soil on the right, pale once worn. */
    public static void tray(GuiGraphics g, int x, int y, GreenhouseMachine tower, int tray) {
        bevel(g, x, y, 18, 18, 0xFF4A3424, 0xFF241810, 0xFFE6EEE0);
        g.fill(x, y + 18, x + 18, y + 21, BAR);
        g.fill(x + 1, y + 19, x + 1 + Math.round(16 * tower.grown(tray)), y + 20, GROWTH);
        g.fill(x + 18, y, x + 21, y + 21, BAR);
        int high = Math.round(19 * tower.soil(tray));
        g.fill(x + 19, y + 20 - high, x + 20, y + 20, soil(tower.soil(tray)));
    }

    static int soil(float fertility) {
        return FastColor.ARGB32.lerp(fertility, WORN, RICH);
    }

    private static void live(GuiGraphics g, GreenhouseMachine tower) {
        float partial = partialTick();
        int state = tower.readout(STATE);
        boolean tired = false;
        for (int i = 0; i < TRAYS; i++) tired |= tower.soil(i) < WORN_OUT;
        write(g, Component.literal(tower.readout(PACE) + "%"), PRESSURE_X + 0.5F, BIG_Y + 16, 30, LOOK.ink());
        needle(g, LOOK, PRESSURE_X, BIG_Y, BIG, tower.needles.at(PACE_DIAL, partial));
        needle(g, LOOK, HEAT_X, HEAT_Y, SMALL, tower.needles.at(WARM_DIAL, partial));
        glass(g, tower.needles.at(WATER_GLASS, partial), WATER_BLUE);
        window(g, tower, partial);
        write(g, text("growth"), PRESSURE_X, PLATE_Y + 3, 54, CREAM);
        write(g, text("trays", tower.readout(PLANTED), TRAYS), STEAM_X, PLATE_Y + 3, 66, CREAM);
        write(g, text("warmth"), HEAT_X, 52, 46, LOOK.ink());
        write(g, Component.literal(tower.readout(CELSIUS) + "°C"), HEAT_X, 62, 46, LOOK.ink());
        write(g, text("air." + tower.readout(AIR)), HEAT_X, 80, 46, LOOK.ink());
        lamp(g, 0, "greenhouse.lamp.dry", state == DRY ? AMBER : 0);
        lamp(g, 1, "greenhouse.lamp.soil", tired ? AMBER : 0);
        lamp(g, 2, "greenhouse.lamp.cold", state == COLD ? AMBER : 0);
        write(g, text("state." + state), WIDTH / 2F, MESSAGE_Y + 3, WIDTH - 32, state == GROWING ? GREEN : state == OFF || state == NOTHING_PLANTED ? DeskPaint.DULL : AMBER);
    }

    /** The loop as it stands, each tray with its crop. */
    private static void window(GuiGraphics g, GreenhouseMachine tower, float partial) {
        int left = FIRE_X + 2, top = FIRE_Y + 2, right = FIRE_X + FIRE_WIDTH - 2, bottom = FIRE_Y + FIRE_HEIGHT - 2, middle = FIRE_X + FIRE_WIDTH / 2;
        g.fillGradient(left, top, right, bottom, 0xFF8CB8B0, 0xFFC4DCCC);
        for (int x = left + 11; x < right; x += 16) g.fill(x, top, x + 1, bottom, 0xFFE8EEE4);
        DeskPaint.clip(g, left, top, right, bottom);
        float scale = 7;
        int ground = bottom + 15;
        int shine = FastColor.ARGB32.lerp(tower.needles.at(SHINE, partial), 0xFF5A4A58, PINK);
        g.fill(middle - 2, ground - Math.round(8 * scale), middle + 2, ground - Math.round(5.4F * scale), shine);
        for (float y : new float[] { TrayLoop.LOW, TrayLoop.HIGH }) {
            int hub = ground - Math.round(y * scale);
            for (int i = 0; i < 6; i++) {
                double angle = tower.ride(partial) * TrayLoop.LENGTH / TrayLoop.RADIUS + i * Math.PI / 3;
                ray(g, middle, hub, (float) Math.cos(angle), (float) -Math.sin(angle), 1, 10, false, GOLD);
            }
        }
        for (int i = 0; i < 60; i++) {
            TrayLoop.Spot link = TrayLoop.at(i / 60.0);
            int x = middle + Math.round(link.x() * scale), y = ground - Math.round(link.y() * scale);
            g.fill(x, y, x + 1, y + 1, 0xFF3A3E42);
        }
        for (int tray = 0; tray < TRAYS; tray++) {
            TrayLoop.Spot at = TrayLoop.at(tower.ride(partial) + tray / (double) TRAYS);
            int x = middle + Math.round(at.x() * scale), y = ground - Math.round(at.y() * scale);
            if (tower.planted(tray)) {
                float size = 0.35F + 0.4F * tower.grown(tray);
                g.pose().pushPose();
                g.pose().translate(x - 8 * size, y + 1 - 16 * size, 0);
                g.pose().scale(size, size, 1);
                g.renderFakeItem(new ItemStack(tower.crop(tray)), 0, 0);
                g.pose().popPose();
            }
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.fill(x - 5, y + 1, x + 5, y + 3, soil(tower.soil(tray)));
            g.fill(x - 6, y + 2, x + 6, y + 4, 0xFFF0F4EA);
            g.pose().popPose();
        }
        g.disableScissor();
    }
}
