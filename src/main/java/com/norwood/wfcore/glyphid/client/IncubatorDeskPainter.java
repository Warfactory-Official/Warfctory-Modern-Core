package com.norwood.wfcore.glyphid.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import com.norwood.wfcore.glyphid.IncubatorMachine;
import com.norwood.wfcore.power.heat.client.HeatPaint;
import com.norwood.wfcore.reactor.client.DeskPaint;
import com.wf.wflib.colony.api.GlyphidEggs;

import static com.norwood.wfcore.glyphid.IncubatorDesk.text;
import static com.norwood.wfcore.glyphid.IncubatorMachine.*;
import static com.norwood.wfcore.power.heat.BedDesk.*;
import static com.norwood.wfcore.power.heat.BoilerDesk.*;
import static com.norwood.wfcore.power.heat.client.HeatPaint.*;
import static com.norwood.wfcore.reactor.client.DeskPaint.*;

/** Paint of {@link com.norwood.wfcore.glyphid.IncubatorDesk}. */
public final class IncubatorDeskPainter {

    private static final int WARMTH = 0xFFE59A3C, GLASS_EDGE = 0xFF8FA0A4, IN_ROW = 4;

    private IncubatorDeskPainter() {}

    public static void paint(GuiGraphics g, int x, int y, IncubatorMachine row) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.blit(FarmDeskPainter.LOOK.sheet(), 0, 0, 0, 0, WIDTH, HEIGHT);
        if (row.isFormed()) live(g, row);
        g.pose().popPose();
    }

    public static void power(GuiGraphics g, int x, int y, IncubatorMachine row, boolean hovered) {
        HeatPaint.power(g, x, y, FarmDeskPainter.LOOK, row, row.needles.at(SWITCH, partialTick()), hovered);
    }

    private static void live(GuiGraphics g, IncubatorMachine row) {
        float partial = partialTick();
        int state = row.readout(STATE), busy = row.readout(BUSY), ink = FarmDeskPainter.LOOK.ink();
        write(g, Component.literal(row.readout(PACE) + "%"), PRESSURE_X + 0.5F, BIG_Y + 16, 30, ink);
        needle(g, FarmDeskPainter.LOOK, PRESSURE_X, BIG_Y, BIG, row.needles.at(PACE_DIAL, partial));
        needle(g, FarmDeskPainter.LOOK, HEAT_X, HEAT_Y, SMALL, row.needles.at(FILL_DIAL, partial));
        glass(g, row.needles.at(NEXT_GLASS, partial), WARMTH);
        for (int pod = 0; pod < row.pods(); pod++) pod(g, row, pod);
        write(g, text("pace"), PRESSURE_X, PLATE_Y + 3, 54, CREAM);
        write(g, text("pods", busy, row.pods()), STEAM_X, PLATE_Y + 3, 66, CREAM);
        write(g, text("fill"), HEAT_X, 52, 46, ink);
        write(g, text("keep", row.wanted()), STEAM_X, STEPS_Y + 6, 72, CREAM);
        lamp(g, 0, "glyphid.lamp.crowded", 2 * busy > row.pods() ? AMBER : 0);
        lamp(g, 1, "glyphid.lamp.full", state == FULL ? AMBER : 0);
        lamp(g, 2, "glyphid.lamp.power", state == NO_POWER ? ALARM : state == WEAK ? AMBER : 0);
        write(g, text("state." + state), WIDTH / 2F, MESSAGE_Y + 3, WIDTH - 32, state == HATCHING ? GREEN : state == NO_POWER ? ALARM : state == FULL || state == WEAK ? AMBER : DeskPaint.DULL);
    }

    private static void pod(GuiGraphics g, IncubatorMachine row, int pod) {
        int x = FIRE_X + 4 + pod % IN_ROW * 17, y = FIRE_Y + 4 + pod / IN_ROW * 31;
        ResourceLocation caste = row.egg(pod);
        bevel(g, x, y, 15, 24, caste == null ? 0xFF1C2022 : 0xFF4A2E18, GLASS_EDGE, 0xFF3A4446);
        g.fill(x, y + 25, x + 15, y + 28, PLATE);
        if (caste == null) return;
        g.fill(x + 1, y + 26, x + 1 + Math.round(13 * row.done(pod)), y + 27, WARMTH);
        g.pose().pushPose();
        g.pose().translate(x + 0.5F, y + 7, 0);
        g.pose().scale(0.875F, 0.875F, 1);
        g.renderFakeItem(GlyphidEggs.cold(caste, false), 0, 0);
        g.pose().popPose();
    }
}
