package com.norwood.wfcore.power.heat.client;

import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.power.heat.DeskControl;
import com.norwood.wfcore.power.heat.DeskOwner;

import static com.norwood.wfcore.power.heat.BoilerDesk.*;
import static com.norwood.wfcore.reactor.client.DeskPaint.ALARM;
import static com.norwood.wfcore.reactor.client.DeskPaint.AMBER;
import static com.norwood.wfcore.reactor.client.DeskPaint.GREEN;
import static com.norwood.wfcore.reactor.client.DeskPaint.PLATE;
import static com.norwood.wfcore.reactor.client.DeskPaint.ray;
import static com.norwood.wfcore.reactor.client.DeskPaint.write;

/** What the desks of boilers and heating beds share. */
public final class HeatPaint {

    static final int IDLE = 0xC0FFFFFF;

    /** @param ink print on the gauge faces; @param plate print on the bezel metal */
    public record Look(ResourceLocation sheet, int ink, int needle, int hub, int plate) {

        public Look(String sheet, int ink, int needle, int hub, int plate) {
            this(WFCore.id("textures/gui/boiler/" + sheet + ".png"), ink, needle, hub, plate);
        }
    }

    private HeatPaint() {}

    public static float partialTick() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    }

    public static void needle(GuiGraphics g, Look look, int x, int y, int radius, float share) {
        float angle = (0.75F + 1.5F * Mth.clamp(share, 0, 1.03F)) * Mth.PI, dx = Mth.cos(angle), dy = Mth.sin(angle);
        boolean big = radius == BIG;
        ray(g, x, y, dx, dy, -radius / 5, radius - 7, big, look.needle);
        int hub = big ? 3 : 1;
        g.fill(x - hub + 1, y - hub, x + hub, y + hub + 1, look.hub);
        g.fill(x - hub, y - hub + 1, x + hub + 1, y + hub, look.hub);
        if (big) g.fill(x - 1, y - 1, x + 1, y + 1, FastColor.ARGB32.lerp(0.5F, look.hub, 0xFFFFFFFF));
    }

    /** Marks the temperatures the work wants on the big dial and writes the one it has. */
    static void thermometer(GuiGraphics g, Look look, int celsius, int from, int to) {
        for (int at = from; at <= to && to > 0; at += 8) {
            float angle = (0.75F + 1.5F * at / DIAL) * Mth.PI;
            ray(g, PRESSURE_X, BIG_Y, Mth.cos(angle), Mth.sin(angle), BIG - 11, BIG - 6, true, 0xFF3F9A3C);
        }
        write(g, Component.literal(celsius + "°"), PRESSURE_X + 0.5F, BIG_Y + 16, 30, look.ink);
    }

    /** Dark red over orange to nearly white. */
    public static int heat(float share) {
        return share < 0.5F ? FastColor.ARGB32.lerp(2 * share, 0xFF4A1410, 0xFFF07A1C) : FastColor.ARGB32.lerp(2 * share - 1, 0xFFF07A1C, 0xFFFFF0B0);
    }

    static Component work(String melting, int celsius, int from, int to, int lost) {
        return to > 0 && celsius > to ? label("heat.too_hot", Math.round(lost / 10F)) : celsius < from ? label("heat.too_cold") :
                lost >= 5 ? label("heat.lost", Math.round(lost / 10F)) : label(melting);
    }

    public static void glass(GuiGraphics g, float share, int liquid) {
        int left = GLASS_X + 4, right = GLASS_X + 12, bottom = GLASS_Y + 72, top = bottom - Math.round(64 * Mth.clamp(share, 0, 1));
        if (top < bottom) {
            g.fill(left, top, right, bottom, liquid);
            g.fill(right - 2, top, right, bottom, FastColor.ARGB32.lerp(0.2F, liquid, 0xFF000000));
            g.fill(left, top, right, top + 1, FastColor.ARGB32.lerp(0.5F, liquid, 0xFFFFFFFF));
        }
        g.fill(left + 1, GLASS_Y + 10, left + 2, bottom - 2, 0x60FFFFFF);
    }

    public static void lamp(GuiGraphics g, int row, String key, int lit) {
        int top = LAMP_Y + row * LAMP_STEP;
        boolean on = lit != 0 && (lit != ALARM || System.currentTimeMillis() % 1000 < 650);
        if (on) {
            g.fill(LAMP_X + 1, top + 1, LAMP_X + LAMP_WIDTH - 1, top + 12, lit);
            g.fill(LAMP_X + 1, top + 1, LAMP_X + LAMP_WIDTH - 1, top + 2, FastColor.ARGB32.lerp(0.5F, lit, 0xFFFFFFFF));
        }
        write(g, label(key), LAMP_X + LAMP_WIDTH / 2F, top + 3, LAMP_WIDTH - 6, on ? PLATE : 0xFF8A8D90);
    }

    /** Switches the machine on and off; {@code open} 0 to 1. Painted at the button's own corner. */
    public static void power(GuiGraphics g, int x, int y, Look look, DeskOwner machine, float open, boolean hovered) {
        boolean on = machine.isWorkingEnabled();
        int frame = machine.control() == DeskControl.WHEEL ? Math.round(open * 20) % machine.control().frames : Math.round(open * (machine.control().frames - 1));
        g.blit(look.sheet, x, y, CONTROL * frame, HEIGHT + (hovered ? CONTROL : 0), CONTROL, CONTROL);
        if (machine.control() == DeskControl.BUTTON) {
            write(g, label(on ? "on" : "off"), x + CONTROL / 2F, y + (on ? 16 : 15), 26, 0xFFFFFFFF);
        } else {
            int side = x + CONTROL + (machine.control() == DeskControl.WHEEL ? 11 : 2);
            write(g, label("on"), side, y + 6, 18, on ? GREEN : IDLE);
            write(g, label("off"), side, y + 26, 18, on ? IDLE : AMBER);
        }
    }
}
