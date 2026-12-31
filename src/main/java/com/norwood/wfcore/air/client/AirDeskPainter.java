package com.norwood.wfcore.air.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import com.norwood.wfcore.air.AirCollectorMachine;
import com.norwood.wfcore.power.heat.client.HeatPaint;
import com.norwood.wfcore.power.turbine.RotorRack;
import com.norwood.wfcore.reactor.client.DeskPaint;

import static com.norwood.wfcore.air.AirCollectorMachine.*;
import static com.norwood.wfcore.air.AirDesk.text;
import static com.norwood.wfcore.power.heat.BedDesk.*;
import static com.norwood.wfcore.power.heat.BoilerDesk.*;
import static com.norwood.wfcore.power.heat.client.HeatPaint.*;
import static com.norwood.wfcore.reactor.client.DeskPaint.*;

/** Paint of {@link com.norwood.wfcore.air.AirDesk}. */
public final class AirDeskPainter {

    private static final HeatPaint.Look LOOK = new HeatPaint.Look("bed_air", 0xFF1C2A34, 0xFF2A78B4, 0xFF4A5A66, PLATE);
    private static final int GRIME = 0xFF7A6242, ICE = 0xFF7FC4E8, FROM = 20, TO = -190, CLOGGED = 80;

    private AirDeskPainter() {}

    public static void paint(GuiGraphics g, int x, int y, AirCollectorMachine air) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.blit(LOOK.sheet(), 0, 0, 0, 0, WIDTH, HEIGHT);
        if (air.isFormed()) live(g, air);
        g.pose().popPose();
    }

    public static void power(GuiGraphics g, int x, int y, AirCollectorMachine air, boolean hovered) {
        HeatPaint.power(g, x, y, LOOK, air, air.needles.at(SWITCH, partialTick()), hovered);
    }

    public static void cut(GuiGraphics g, int x, int y, int wide, AirCollectorMachine air, int level, boolean hovered) {
        boolean lit = level == air.cut();
        g.fill(x, y, x + wide, y + STEPS_HEIGHT, PLATE);
        bevel(g, x + 1, y + 1, wide - 2, STEPS_HEIGHT - 2, lit ? ICE : hovered ? 0xFF6A6E72 : 0xFF43474B, 0x60FFFFFF, 0x50000000);
        write(g, Component.literal(String.valueOf(level)), x + wide / 2F, y + 6, wide - 4, lit ? PLATE : DeskPaint.DULL);
    }

    private static void live(GuiGraphics g, AirCollectorMachine air) {
        float partial = partialTick();
        int state = air.readout(STATE), dirtiest = 0, bare = 0;
        for (int i = 0; i < FILTERS; i++) {
            dirtiest = Math.max(dirtiest, air.dirt(i));
            if (air.dirt(i) == NO_FILTER) bare++;
        }
        float cold = air.needles.at(COLD_DIAL, partial);
        needle(g, LOOK, PRESSURE_X, BIG_Y, BIG, cold);
        write(g, Component.literal(Math.round(FROM + (TO - FROM) * cold) + "°"), PRESSURE_X + 0.5F, BIG_Y + 16, 30, LOOK.ink());
        needle(g, LOOK, HEAT_X, HEAT_Y, SMALL, air.needles.at(FLOW_DIAL, partial));
        glass(g, air.needles.at(DUST_GLASS, partial), GRIME);
        write(g, text("cold"), PRESSURE_X, PLATE_Y + 3, 54, CREAM);
        write(g, text("filters"), STEAM_X, PLATE_Y + 3, 66, CREAM);
        write(g, text("cut"), STEAM_X, TURN_Y + 3, 72, DeskPaint.DULL);
        boolean fan = RotorRack.isWearingOut(air.rotorData()) || bare > 0 && state != OFF;
        lamp(g, 0, "air.lamp.filter", dirtiest >= CLOGGED ? dirtiest >= 100 ? ALARM : AMBER : 0);
        lamp(g, 1, "air.lamp.fan", state == NO_FANS || fan ? ALARM : 0);
        lamp(g, 2, "air.lamp.vent", air.readout(VENTED) == 1 ? AMBER : 0);
        write(g, state == WORKING && bare > 0 ? text("state.grit") : state == COOLING ? text("state.4", air.readout(COLD)) : text("state." + state), WIDTH / 2F, MESSAGE_Y + 3, WIDTH - 32,
                state == WORKING ? bare > 0 ? AMBER : GREEN : state == COOLING ? ICE : state == OFF ? DeskPaint.DULL : AMBER);
    }
}
