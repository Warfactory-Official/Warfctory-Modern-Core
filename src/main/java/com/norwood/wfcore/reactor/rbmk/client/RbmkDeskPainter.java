package com.norwood.wfcore.reactor.rbmk.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import com.norwood.wfcore.reactor.RodHost;
import com.norwood.wfcore.reactor.rbmk.RbmkMachine;
import com.norwood.wfcore.reactor.rbmk.RbmkShape;
import com.norwood.wfcore.reactor.rbmk.RbmkSim;

import static com.norwood.wfcore.reactor.client.DeskPaint.*;
import static com.norwood.wfcore.reactor.rbmk.RbmkDesk.*;

/** Paint of {@link com.norwood.wfcore.reactor.rbmk.RbmkDesk}. */
public final class RbmkDeskPainter {

    private static final String KEY = "wfcore.reactor.rbmk.desk.";
    private static final int[] GROUPS = { 0xFFC43028, 0xFFD6BE32, 0xFF3CA046, 0xFF3264C8, 0xFF823CB4 };
    private static final int HEAT = 0, RODS = 1, FUEL = 2, FLUX = 3, END = WIDTH - 8, DIAL_Y = 43, STRIP_Y = 76, SLOT_Y = LEVER_Y + 12, SLOT = 24, EMPTY = 0xFF2C332D,
            QUIET = 0xFF56645A;
    /** Per column type, where a view has nothing to tell about it. */
    private static final int[] KINDS = { 0, QUIET, QUIET, 0xFF7D929A, QUIET, QUIET, 0xFF3B3E42, 0xFF5D7A96, 0xFF38513F, 0xFF6FA9B8, QUIET };
    private static final int DIAL = 21;
    private static final float BRIGHT_FLUX = 100;
    private static final ResourceLocation SHEET = sheet("rbmk");

    private RbmkDeskPainter() {}

    public static void paint(GuiGraphics g, int x, int y, RbmkMachine reactor, CompoundTag data, int view) {
        float limit = Math.max(1, data.getInt("limit")), warn = data.getInt("warn") / limit;
        int heat = data.getInt("heat"), flux = data.getInt("flux"), power = data.getInt("power"), peak = data.getInt("peak");
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        blit(g, SHEET, 0, 0, 0, 0, WIDTH, HEIGHT);
        bevel(g, MAP_X, MAP_Y, MAP + 8, MAP + 8, RECESS, SHADE, LIGHT);
        plate(g, MAP_X, 5, MAP + 8, Component.translatable("block.wfcore.rbmk"), CREAM);
        map(g, reactor, data, view, limit);
        paper(g, RIGHT, STRIP_Y, END, STRIP_Y + 25);

        dial(g, dialX(0), DIAL_Y, DIAL, heat / limit, warn, -1);
        dial(g, dialX(1), DIAL_Y, DIAL, flux / scale(flux), 1, -1);
        dial(g, dialX(2), DIAL_Y, DIAL, power / scale(power), 1, -1);
        strip(g, RIGHT, STRIP_Y, END, STRIP_Y + 25, reactor.trend(), warn);

        String[] values = { heat + " °C", Integer.toString(flux), power + " EU/t" }, keys = { "heat", "flux", "steam" };
        for (int i = 0; i < 3; i++) {
            write(g, Component.translatable(KEY + keys[i]), dialX(i), DIAL_Y + 7, 24, FAINT);
            plate(g, dialX(i) - 24, DIAL_Y + 20, 48, Component.literal(values[i]), i == 0 && heat / limit >= warn ? ALARM : i == 2 ? DIGITS : CREAM);
        }
        levers(g, data.getByteArray("targets"), reactor);
        plate(g, AZ5_X - 25, 140, 50, Component.literal(peak == 0 ? "..." : "→ " + peak + " °C"), peak >= limit ? ALARM : peak >= limit * warn ? AMBER : GREEN);

        String state = data.getString("state");
        String[] lamps = { "heat", "az5", "loose", "xenon", "steam", "rod", "stopped" };
        int[] lit = { heat / limit >= warn ? ALARM : 0, peak >= limit * warn ? peak >= limit ? ALARM : AMBER : 0, data.getBoolean("loose") ? AMBER : 0, data.getInt("xenon") >= 50 ? AMBER : 0,
                data.getBoolean("dry") ? ALARM : 0, data.getBoolean("spent") ? AMBER : 0, data.getBoolean("on") ? 0 : AMBER };
        for (int i = 0; i < lamps.length; i++) lamp(g, 9 + 43 * i, 167, 43, Component.translatable(KEY + "lamp." + lamps[i]), lit[i]);
        plate(g, 60, 188, WIDTH - 120, Component.translatable(KEY + "state." + state), switch (state) {
            case "running" -> GREEN;
            case "scrammed", "loose" -> AMBER;
            case "unfuelled", "idle" -> DULL;
            default -> ALARM;
        });
        g.pose().popPose();
    }

    private static int dialX(int i) {
        return 182 + 51 * i;
    }

    /** End of a dial that shows {@code value}: 1, 2 or 5 and zeros. */
    private static float scale(int value) {
        float end = 100;
        for (int i = 0; end < value; i++) end *= i % 3 == 1 ? 2.5F : 2;
        return end;
    }

    private static void levers(GuiGraphics g, byte[] targets, RbmkMachine reactor) {
        float[] now = new float[RbmkSim.GROUPS];
        int[] rods = new int[RbmkSim.GROUPS];
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            if (reactor.columnType(i) != RbmkSim.CONTROL) continue;
            now[reactor.group(i)] += reactor.level(i);
            rods[reactor.group(i)]++;
        }
        for (int group = 0; group < targets.length; group++) {
            int left = RIGHT + LEVER * group, knob = SLOT_Y + 2 + Math.round((SLOT - 7) * (1 - targets[group] / 100F));
            bevel(g, left, SLOT_Y, LEVER - 2, SLOT, PLATE, SHADE, LIGHT);
            if (rods[group] > 0) {
                int high = Math.round((SLOT - 2) * now[group] / rods[group]);
                g.fill(left + 7, SLOT_Y + SLOT - 1 - high, left + 10, SLOT_Y + SLOT - 1, GROUPS[group]);
            }
            bevel(g, left + 2, knob, LEVER - 6, 4, GROUPS[group], 0x80FFFFFF, 0x80000000);
            plate(g, left, LEVER_Y + 49, LEVER - 2, Component.literal(targets[group] + "%"), rods[group] == 0 ? FAINT : CREAM);
        }
    }

    public static void button(GuiGraphics g, int w, int h, Component text, boolean lit, boolean hovered) {
        com.norwood.wfcore.reactor.client.DeskPaint.button(g, 0, 0, w, h, text, lit ? TARGET : 0, hovered);
    }

    public static void az5(GuiGraphics g, boolean armed, boolean hovered) {
        blit(g, SHEET, 0, 0, 320 + (armed ? 0 : 72) + (hovered ? 36 : 0), 0, 36, 36);
        write(g, Component.literal("AZ-5"), 18, armed ? 13 : 14, 22, 0xFFFFFFFF);
    }

    private static void map(GuiGraphics g, RbmkMachine reactor, CompoundTag data, int view, float limit) {
        RbmkShape shape = reactor.shape();
        byte[] poison = data.getByteArray("poison");
        int size = tile(shape) - 1;
        for (int z = 0; z < shape.deep; z++) {
            for (int x = 0; x < shape.wide; x++) {
                if (!shape.column(x, z)) continue;
                int i = z * RbmkSim.WIDTH + x, type = shape.type(x, z), left = left(shape, x), top = top(shape, z);
                g.fill(left, top, left + size, top + size, view == HEAT ? heat(reactor.heat(i) / limit) : fill(reactor, poison, i, type, view));
                if (type == RbmkSim.CONTROL || type == RbmkSim.AUTO) rod(g, left, top, size, reactor, i, type, view == RODS);
                else if (type == RbmkSim.FUEL && view != FUEL) g.renderOutline(left, top, size, size, reactor.shownShare(i) == RodHost.NO_ROD ? QUIET : CREAM);
            }
        }
    }

    /** Withdrawn part of the channel dark, the rod in its group's colour. */
    private static void rod(GuiGraphics g, int left, int top, int size, RbmkMachine reactor, int i, int type, boolean full) {
        int colour = type == RbmkSim.AUTO ? DIGITS : GROUPS[reactor.group(i)];
        if (full) {
            g.fill(left + 1, top + 1, left + size - 1, top + size - 1, EMPTY);
            g.fill(left + 1, top + 1, left + size - 1, top + 1 + Math.round((size - 2) * (1 - reactor.level(i))), colour);
        }
        g.renderOutline(left, top, size, size, colour);
    }

    private static int fill(RbmkMachine reactor, byte[] poison, int i, int type, int view) {
        if (type == RbmkSim.IRRADIATION && view != RODS) return mix(EMPTY, 0xFF5AC8D2, reactor.level(i));
        if (type != RbmkSim.FUEL || view == RODS) return KINDS[type];
        byte share = reactor.shownShare(i);
        if (share == RodHost.NO_ROD) return EMPTY;
        if (view == FLUX) return mix(EMPTY, 0xFF6FE9FF, Mth.sqrt(Math.min(1, reactor.flux(i) / BRIGHT_FLUX)));
        if (view != FUEL) return mix(EMPTY, 0xFFC77BFF, i < poison.length ? poison[i] / 100F : 0);
        if (share == RodHost.SPENT) return System.currentTimeMillis() % 1000 < 500 ? ALARM : EMPTY;
        float left = RodHost.left(share);
        return left > 0.6F ? GREEN : left > 0.3F ? AMBER : ALARM;
    }

    private static int heat(float share) {
        return share < 0.33F ? mix(0xFF35505E, 0xFF5E9E5A, share / 0.33F) : share < 0.66F ? mix(0xFF5E9E5A, AMBER, share / 0.33F - 1) :
                mix(AMBER, ALARM, Math.min(1, share / 0.33F - 2));
    }

    private static int mix(int from, int to, float share) {
        int colour = 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) colour |= Mth.lerpInt(share, from >> shift & 255, to >> shift & 255) << shift;
        return colour;
    }
}
