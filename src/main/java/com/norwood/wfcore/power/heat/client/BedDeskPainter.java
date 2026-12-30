package com.norwood.wfcore.power.heat.client;

import com.norwood.wfcore.power.heat.ElectricHeaterMachine;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

import com.norwood.wfcore.power.heat.HeatBed;
import com.norwood.wfcore.power.heat.HeaterMachine;
import com.norwood.wfcore.reactor.client.DeskPaint;

import static com.norwood.wfcore.power.heat.BedDesk.*;
import static com.norwood.wfcore.power.heat.BoilerDesk.*;
import static com.norwood.wfcore.power.heat.client.HeatPaint.*;
import static com.norwood.wfcore.reactor.client.DeskPaint.AMBER;
import static com.norwood.wfcore.reactor.client.DeskPaint.CREAM;
import static com.norwood.wfcore.reactor.client.DeskPaint.GREEN;
import static com.norwood.wfcore.reactor.client.DeskPaint.PLATE;
import static com.norwood.wfcore.reactor.client.DeskPaint.TARGET;
import static com.norwood.wfcore.reactor.client.DeskPaint.ray;
import static com.norwood.wfcore.reactor.client.DeskPaint.write;

/** Paint of {@link com.norwood.wfcore.power.heat.BedDesk}. */
public final class BedDeskPainter {

    private static final Look BRICK = new Look("bed_brick", 0xFF3A2614, 0xFFA3241A, 0xFF624E26, PLATE),
            STEEL = new Look("bed_steel", 0xFF1D1D1D, 0xFFC2261C, 0xFF262524, 0xFFFFFFFF),
            OIL = new Look("bed_oil", 0xFF1F3322, 0xFFC2521C, 0xFF1F2B21, 0xFFFFFFFF),
            ELECTRIC = new Look("bed_electric", 0xFF23262C, 0xFF2A62B8, 0xFF4A4C55, PLATE);
    private static final int COAL = 0xFF3A3634, LIQUID = 0xFF8A5A24, CRYSTAL = 0xFF9DB08A, UNLIT = 0xFF6C7862, INK = 0xFF1C2619, GHOST = 0x16000000;
    /** Lit segments per digit, bits from the top clockwise, the middle last. */
    private static final int[] DIGITS = { 0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F };
    /** Outermost first. */
    private static final int[] FLAME = { 0xFFB3300F, 0xFFF07A1C, 0xFFFFD24A }, JET = { 0xFF2A5FC4, 0xFFF08A2C, 0xFFFFE08A };
    private static final float[] LAYERS = { 1, 0.72F, 0.4F };
    private static final int PIXEL = 2, COLD = 0xFF4A4644, NOZZLES = 4;

    private BedDeskPainter() {}

    private static Look look(HeatBed kind) {
        return switch (kind) {
            case BRICK -> BRICK;
            case STEEL -> STEEL;
            case OIL -> OIL;
            case ELECTRIC -> ELECTRIC;
        };
    }

    public static void paint(GuiGraphics g, int x, int y, HeaterMachine bed) {
        Look look = look(bed.kind);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.blit(look.sheet(), 0, 0, 0, 0, WIDTH, HEIGHT);
        if (bed.isFormed()) live(g, bed, look);
        g.pose().popPose();
    }

    private static void live(GuiGraphics g, HeaterMachine bed, Look look) {
        float partial = partialTick(), burn = bed.needles.at(0, partial);
        int level = bed.getLevelSetting(), most = bed.maxLevel(), state = bed.readout(HeaterMachine.STATE);
        boolean lcd = bed.kind == HeatBed.ELECTRIC;
        if (lcd) displays(g, bed, burn, bed.needles.at(1, partial), bed.needles.at(2, partial));
        else dials(g, bed, look, burn, partial);
        if (lcd) coils(g, burn);
        else fire(g, bed.kind == HeatBed.OIL, burn);
        if (bed.kind == HeatBed.BRICK) cover(g, bed.needles.at(4, partial));
        else if (!lcd) grate(g);

        write(g, label("heat"), PRESSURE_X, PLATE_Y + 3, 54, CREAM);
        write(g, label(bed.kind == HeatBed.BRICK ? "bed.air" : "bed.level", level, most), STEAM_X, PLATE_Y + 3, 66, CREAM);
        if (!lcd) {
            write(g, label("bed.stored"), HEAT_X, 53, 46, 0xFFFFFFFF);
            write(g, label("bed." + bed.kind.fuel), HEAT_X, 69, 46, 0xFFFFFFFF);
            write(g, Component.literal(bed.readout(HeaterMachine.FUEL) / 10 + "%"), HEAT_X, 80, 44, 0xFFFFFFFF);
        }

        for (int i = 1; i <= most && bed.kind != HeatBed.BRICK; i++) {
            int left = step(i, most), right = step(i + 1, most) - 1, top = STEPS_Y + (most - i) * (STEPS_HEIGHT - 6) / most, bottom = STEPS_Y + STEPS_HEIGHT;
            g.fill(left, top, right, bottom, PLATE);
            int lit = i > level ? 0xFF3A3C3E : FastColor.ARGB32.lerp(i / (float) most, 0xFFE8A030, 0xFFE0401C);
            DeskPaint.bevel(g, left + 1, top + 1, right - left - 2, bottom - top - 2, lit, 0x60FFFFFF, 0x50000000);
        }

        if (bed instanceof ElectricHeaterMachine electric) {
            crystal(g, FIRE_X, THERMOSTAT_Y, FIRE_WIDTH, THERMOSTAT_HEIGHT, bed.isWorkingEnabled() ? CRYSTAL : UNLIT);
            write(g, Component.literal("-"), FIRE_X + 7, THERMOSTAT_Y + 4, 10, INK);
            write(g, Component.literal(electric.getThermostat() + " °C"), FIRE_X + FIRE_WIDTH / 2F, THERMOSTAT_Y + 4, 50, INK);
            write(g, Component.literal("+"), FIRE_X + FIRE_WIDTH - 7, THERMOSTAT_Y + 4, 10, INK);
        }
        lamp(g, 0, "bed.lamp." + bed.kind.fuel, state == HeaterMachine.NO_FUEL ? AMBER : 0);
        lamp(g, 1, "bed.lamp.unused", state == HeaterMachine.UNUSED ? AMBER : 0);
        lamp(g, 2, "bed.lamp.too_high", state == HeaterMachine.TOO_HIGH ? AMBER : 0);
        write(g, state == HeaterMachine.NO_FUEL ? label("bed.state.no_" + bed.kind.fuel) :
                bed.kind == HeatBed.BRICK && (state == HeaterMachine.TURNED_DOWN || state == HeaterMachine.TOO_HIGH) ? label("bed.state.pit" + state) : label("bed.state." + state), WIDTH / 2F, MESSAGE_Y + 3, WIDTH - 32,
                lcd ? INK : state == HeaterMachine.RUNNING ? GREEN : state == HeaterMachine.OFF ? DeskPaint.DULL : AMBER);
    }

    private static void dials(GuiGraphics g, HeaterMachine bed, Look look, float burn, float partial) {
        int level = bed.getLevelSetting(), most = bed.maxLevel();
        write(g, Component.literal(Integer.toString(bed.readout(HeaterMachine.MADE))), PRESSURE_X + 0.5F, BIG_Y + 16, 30, look.ink());
        float mark = (0.75F + 1.5F * level / most) * Mth.PI;
        ray(g, PRESSURE_X, BIG_Y, Mth.cos(mark), Mth.sin(mark), BIG - 11, BIG - 5, true, TARGET);
        needle(g, look, PRESSURE_X, BIG_Y, BIG, burn);
        needle(g, look, HEAT_X, HEAT_Y, SMALL, bed.needles.at(1, partial));
        glass(g, bed.needles.at(2, partial), switch (bed.kind) {
            case BRICK, STEEL -> COAL;
            case OIL -> LIQUID;
            case ELECTRIC -> throw new IllegalStateException();
        });
    }

    private static void displays(GuiGraphics g, HeaterMachine bed, float burn, float stored, float energy) {
        int light = bed.isWorkingEnabled() ? CRYSTAL : UNLIT, most = bed.maxLevel(), wide = (LCD_WIDTH - 10) / most;
        crystal(g, LCD_X, LCD_Y, LCD_WIDTH, LCD_HEIGHT, light);
        crystal(g, SIDE_X, LCD_Y, SIDE_WIDTH, 2 * SIDE_HEIGHT, light);
        crystal(g, 12, MESSAGE_Y, WIDTH - 24, 13, light);
        number(g, LCD_X + 5, LCD_Y + 6, 4, 11, 10, 2, bed.readout(HeaterMachine.MADE));
        write(g, Component.literal("EU/t"), LCD_X + LCD_WIDTH / 2F, LCD_Y + 32, 40, INK);
        for (int i = 0; i < most; i++) {
            int left = LCD_X + 6 + i * wide, high = 3 + i;
            g.fill(left, LCD_Y + 58 - high, left + wide - 1, LCD_Y + 58, i < Math.round(burn * most) ? INK : GHOST);
            if (i < bed.getLevelSetting()) g.fill(left, LCD_Y + 60, left + wide - 1, LCD_Y + 62, INK);
        }
        gauge(g, LCD_Y, "bed.stored", bed.readout(HeaterMachine.STORED) / 10, stored);
        g.fill(SIDE_X + 4, LCD_Y + SIDE_HEIGHT, SIDE_X + SIDE_WIDTH - 4, LCD_Y + SIDE_HEIGHT + 1, INK);
        gauge(g, LCD_Y + SIDE_HEIGHT, "bed." + bed.kind.fuel, bed.readout(HeaterMachine.FUEL) / 10, energy);
    }

    private static void crystal(GuiGraphics g, int x, int y, int width, int height, int light) {
        g.fill(x + 1, y + 1, x + width - 1, y + height - 1, light);
        g.fill(x + 1, y + 1, x + width - 1, y + 2, 0x50000000);
        g.fill(x + 1, y + 1, x + 2, y + height - 1, 0x30000000);
    }

    private static void gauge(GuiGraphics g, int y, String key, int percent, float share) {
        write(g, label(key), SIDE_X + SIDE_WIDTH / 2F, y + 4, SIDE_WIDTH - 10, INK);
        number(g, SIDE_X + 13, y + 14, 3, 6, 6, 1, percent);
        write(g, Component.literal("%"), SIDE_X + 47, y + 18, 10, INK);
        for (int i = 0; i < 10; i++) {
            g.fill(SIDE_X + 6 + 5 * i, y + 32, SIDE_X + 10 + 5 * i, y + 38, i < Math.round(10 * share) ? INK : GHOST);
        }
    }

    /** Seven-segment digits, flush right; the dark ones stay faintly visible. */
    private static void number(GuiGraphics g, int x, int y, int digits, int width, int half, int thick, int value) {
        for (int i = digits - 1; i >= 0; i--, value /= 10) {
            int on = value > 0 || i == digits - 1 ? DIGITS[value % 10] : 0, left = x + i * (width + thick + 2), right = left + width, middle = y + half, bottom = y + 2 * half;
            int[][] segments = { { left + thick, y, right - thick, y + thick }, { right - thick, y + thick, right, middle }, { right - thick, middle + thick, right, bottom },
                    { left + thick, bottom, right - thick, bottom + thick }, { left, middle + thick, left + thick, bottom }, { left, y + thick, left + thick, middle },
                    { left + thick, middle, right - thick, middle + thick } };
            for (int bit = 0; bit < segments.length; bit++) {
                int[] s = segments[bit];
                g.fill(s[0], s[1], s[2], s[3], (on >> bit & 1) == 1 ? INK : GHOST);
            }
        }
    }

    /** Behind the grate; {@code jets}: from the burner's nozzles instead of a bed of coals. */
    private static void fire(GuiGraphics g, boolean jets, float burn) {
        int left = FIRE_X + 3, right = FIRE_X + FIRE_WIDTH - 3, floor = FIRE_Y + FIRE_HEIGHT - 8, room = FIRE_HEIGHT - 13;
        float time = System.currentTimeMillis() / 90 % 100_000;
        int[] colours = jets ? JET : FLAME;
        if (burn > 0.01F) {
            float full = room * (0.35F + 0.65F * burn);
            for (int at = left; at < right; at += PIXEL) {
                float shape = jets ? Math.abs(Mth.sin((at - left) * NOZZLES * Mth.PI / (right - left))) : 0.8F;
                float lick = 0.62F + 0.2F * Mth.sin(at * 0.55F + time * 0.9F) + 0.18F * Mth.sin(at * 1.31F - time * 1.7F);
                for (int i = 0; i < colours.length; i++) {
                    int high = PIXEL * Math.round(full * shape * lick * LAYERS[i] / PIXEL);
                    if (high > 0) g.fill(at, floor - high, Math.min(right, at + PIXEL), floor, colours[i]);
                }
            }
        }
        if (jets) {
            for (int i = 0; i < NOZZLES; i++) {
                int middle = left + (2 * i + 1) * (right - left) / (2 * NOZZLES);
                g.fill(middle - 4, floor - 2, middle + 4, floor + 5, 0xFF5E6468);
                g.fill(middle - 4, floor - 2, middle + 4, floor - 1, 0xFFA4ABB0);
            }
        } else {
            for (int at = left; at < right; at += 4) {
                int high = 3 + (at * 7919 >> 3 & 3);
                float glow = burn * (0.6F + 0.4F * Mth.sin(at * 2.1F + time * 0.35F));
                g.fill(at, floor + 5 - high, Math.min(right, at + 4), floor + 5, FastColor.ARGB32.lerp(Mth.clamp(glow, 0, 1), 0xFF24201E, 0xFFFF7A22));
            }
        }
    }

    private static void grate(GuiGraphics g) {
        for (int i = 1; i < 6; i++) {
            int bar = FIRE_X + i * FIRE_WIDTH / 6;
            g.fill(bar - 1, FIRE_Y + 3, bar + 1, FIRE_Y + FIRE_HEIGHT - 3, 0xFF2A2A2B);
            g.fill(bar - 1, FIRE_Y + 3, bar, FIRE_Y + FIRE_HEIGHT - 3, 0xFF5A5A5C);
        }
    }

    /** Iron plate that slides off the fire to the right; {@code open} 0 to 1. */
    private static void cover(GuiGraphics g, float open) {
        int right = FIRE_X + FIRE_WIDTH - 2, left = FIRE_X + 2 + Math.round((FIRE_WIDTH - 10) * open), top = FIRE_Y + 4, bottom = FIRE_Y + FIRE_HEIGHT - 4;
        g.fill(FIRE_X + 2, top - 2, right, top, 0xFF6C6A66);
        g.fill(FIRE_X + 2, bottom, right, bottom + 2, 0xFF6C6A66);
        g.fill(Math.max(FIRE_X + 2, left - 2), top, left, bottom, 0x80000000);
        DeskPaint.bevel(g, left, top, right - left, bottom - top, 0xFF7A7874, 0xFFB4B1AA, 0xFF3E3C39);
        for (int band : new int[] { top + 8, bottom - 12 }) {
            DeskPaint.bevel(g, left, band, right - left, 4, 0xFF605E5A, 0xFF93908A, 0xFF33312F);
            for (int bolt = left + 12; bolt < right - 2; bolt += 12) g.fill(bolt, band + 1, bolt + 2, band + 3, 0xFFC9C6BF);
        }
        DeskPaint.bevel(g, left + 2, (top + bottom) / 2 - 7, 3, 14, 0xFFD9AE55, 0xFFF3DC9E, 0xFF775B28);
    }

    public static void slot(GuiGraphics g, int x, int y) {
        DeskPaint.bevel(g, x, y, 18, 18, 0xFF2A211C, 0xFF120D0B, 0xFFB98A4A);
    }

    private static void coils(GuiGraphics g, float burn) {
        int left = FIRE_X + 8, right = FIRE_X + FIRE_WIDTH - 8;
        int metal = burn < 0.5F ? FastColor.ARGB32.lerp(2 * burn, COLD, 0xFFE0401C) : FastColor.ARGB32.lerp(2 * burn - 1, 0xFFE0401C, 0xFFFFC04A);
        int light = FastColor.ARGB32.lerp(0.4F, metal, 0xFFFFFFFF), halo = Math.round(90 * burn) << 24 | 0xFF6A1C;
        for (int row = 0; row < 4; row++) {
            int top = FIRE_Y + 8 + 12 * row;
            g.fill(left - 2, top - 2, right + 2, top + 6, halo);
            g.fill(left, top, right, top + 4, metal);
            g.fill(left, top, right, top + 1, light);
            if (row < 3) {
                int turn = row % 2 == 0 ? right - 4 : left;
                g.fill(turn, top + 4, turn + 4, top + 12, metal);
            }
        }
    }

    /** Painted at the button's own corner. */
    public static void power(GuiGraphics g, int x, int y, HeaterMachine bed, boolean hovered) {
        HeatPaint.power(g, x, y, look(bed.kind), bed, bed.needles.at(3, partialTick()), hovered);
    }

    public static void turn(GuiGraphics g, int x, int y, boolean up, boolean hovered) {
        DeskPaint.button(g, x, y, TURN_WIDTH, TURN_HEIGHT, Component.literal(up ? "+" : "-"), 0, hovered);
    }
}
