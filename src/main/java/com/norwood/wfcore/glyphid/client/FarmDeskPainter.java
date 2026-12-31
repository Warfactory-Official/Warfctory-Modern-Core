package com.norwood.wfcore.glyphid.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import com.norwood.wfcore.glyphid.FarmMachine;
import com.norwood.wfcore.power.heat.client.HeatPaint;
import com.norwood.wfcore.reactor.client.DeskPaint;
import com.wf.wflib.colony.api.GlyphidEggs;

import static com.norwood.wfcore.glyphid.FarmDesk.caste;
import static com.norwood.wfcore.glyphid.FarmDesk.text;
import static com.norwood.wfcore.glyphid.FarmMachine.*;
import static com.norwood.wfcore.power.heat.BedDesk.*;
import static com.norwood.wfcore.power.heat.BoilerDesk.*;
import static com.norwood.wfcore.power.heat.client.HeatPaint.*;
import static com.norwood.wfcore.reactor.client.DeskPaint.*;

/** Paint of {@link com.norwood.wfcore.glyphid.FarmDesk}. */
public final class FarmDeskPainter {

    static final HeatPaint.Look LOOK = new HeatPaint.Look("bed_glyphid", 0xFF2A1C12, 0xFFB3261A, 0xFF6A5A48, PLATE);
    private static final int GAS_BLUE = 0xFF7FB4E0, FLESH = 0xFF5A2A20, VEIN = 0xFF7A3A28, AMNION = 0xFFE29A48;
    private static final int HIGH_STRAIN = 80;

    private FarmDeskPainter() {}

    public static void paint(GuiGraphics g, int x, int y, FarmMachine farm) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.blit(LOOK.sheet(), 0, 0, 0, 0, WIDTH, HEIGHT);
        if (farm.isFormed()) live(g, farm);
        g.pose().popPose();
    }

    public static void power(GuiGraphics g, int x, int y, FarmMachine farm, boolean hovered) {
        HeatPaint.power(g, x, y, LOOK, farm, farm.needles.at(SWITCH, partialTick()), hovered);
    }

    public static void pace(GuiGraphics g, int x, int y, int wide, FarmMachine farm, int level, boolean hovered) {
        boolean lit = level <= farm.pace();
        g.fill(x, y, x + wide, y + STEPS_HEIGHT, PLATE);
        int colour = !lit ? hovered ? 0xFF6A6460 : 0xFF46413E : level == PACES ? ALARM : level == PACES - 1 ? AMBER : GREEN;
        bevel(g, x + 1, y + 1, wide - 2, STEPS_HEIGHT - 2, colour, 0x60FFFFFF, 0x50000000);
        write(g, Component.literal("x" + level), x + wide / 2F, y + 6, wide - 4, lit ? PLATE : DeskPaint.DULL);
    }

    private static void live(GuiGraphics g, FarmMachine farm) {
        float partial = partialTick();
        int state = farm.readout(STATE), strain = farm.readout(STRAIN);
        write(g, Component.literal(strain + "%"), PRESSURE_X + 0.5F, BIG_Y + 16, 30, LOOK.ink());
        needle(g, LOOK, PRESSURE_X, BIG_Y, BIG, farm.needles.at(STRAIN_DIAL, partial));
        needle(g, LOOK, HEAT_X, HEAT_Y, SMALL, farm.needles.at(FOOD_DIAL, partial));
        glass(g, farm.needles.at(GAS_GLASS, partial), GAS_BLUE);
        window(g, farm);
        write(g, text("strain"), PRESSURE_X, PLATE_Y + 3, 54, CREAM);
        ResourceLocation caste = farm.caste();
        write(g, state == NO_QUEEN ? text("empty") : state == GROWING ? text("growing", farm.readout(GROWTH)) : caste == null ? text("unfed") : caste(caste), STEAM_X, PLATE_Y + 3, 66, CREAM);
        write(g, text("food"), HEAT_X, 52, 46, LOOK.ink());
        write(g, text(farm.readout(SEDATED) == 1 ? "sedated" : "awake"), HEAT_X, 66, 46, LOOK.ink());
        write(g, state == NO_QUEEN ? text("cradle") : text("pace"), STEAM_X, TURN_Y + 3, 72, DeskPaint.DULL);
        lamp(g, 0, "glyphid.lamp.strain", strain >= HIGH_STRAIN ? ALARM : 0);
        lamp(g, 1, "glyphid.lamp.food", farm.readout(HUNGER) > 0 ? AMBER : 0);
        lamp(g, 2, "glyphid.lamp.power", state == NO_POWER ? ALARM : state == WEAK ? AMBER : 0);
        write(g, state != NO_QUEEN && strain >= HIGH_STRAIN ? text("state.raging") : text("state." + state), WIDTH / 2F, MESSAGE_Y + 3, WIDTH - 32,
                state == LAYING || state == GROWING ? strain >= HIGH_STRAIN ? ALARM : GREEN : state == NO_QUEEN || state == RESTING ? DeskPaint.DULL : AMBER);
    }

    /** The egg inside her, larger the nearer it is; the queen's own while she grows. */
    private static void window(GuiGraphics g, FarmMachine farm) {
        int left = FIRE_X + 2, top = FIRE_Y + 2, right = FIRE_X + FIRE_WIDTH - 2, bottom = FIRE_Y + FIRE_HEIGHT - 2;
        if (!farm.hasQueen()) return;
        g.fillGradient(left, top, right, bottom, VEIN, FLESH);
        DeskPaint.clip(g, left, top, right, bottom);
        long time = System.currentTimeMillis();
        for (int i = 0; i < 7; i++) {
            int x = left + 4 + i * 10, sway = (int) Math.round(2 * Math.sin(time / 700.0 + i));
            for (int y = top; y < bottom; y += 4) g.fill(x + (y / 4 * 7 + i * 3) % 5 + sway, y, x + (y / 4 * 7 + i * 3) % 5 + sway + 1, y + 4, 0xFF9A4A34);
        }
        boolean young = farm.readout(STATE) == GROWING;
        float done = (young ? farm.readout(GROWTH) : farm.readout(EGG)) / 100F, beat = 1 + 0.03F * (float) Math.sin(time / 260.0);
        ResourceLocation caste = young ? GlyphidEggs.ROYAL_BROOD : farm.caste();
        if (caste != null) {
            float size = (1 + 2.4F * done) * beat;
            int glow = Math.round(9 * size), midX = (left + right) / 2, midY = (top + bottom) / 2;
            for (int y = -glow; y <= glow; y++) {
                int half = (int) Math.sqrt(glow * glow - y * y);
                g.fill(midX - half * 4 / 5, midY + y, midX + half * 4 / 5, midY + y + 1, (0x50 << 24) | (AMNION & 0xFFFFFF));
            }
            g.pose().pushPose();
            g.pose().translate(midX - 8 * size, midY - 8 * size, 0);
            g.pose().scale(size, size, 1);
            g.renderFakeItem(GlyphidEggs.cold(caste, young), 0, 0);
            g.pose().popPose();
        }
        g.disableScissor();
    }
}
