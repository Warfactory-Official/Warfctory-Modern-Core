package com.norwood.wfcore.reactor.zirnox.client;

import com.norwood.wfcore.reactor.RodHost;
import com.norwood.wfcore.reactor.zirnox.ZirnoxDesk;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import static com.norwood.wfcore.reactor.client.DeskPaint.*;
import static com.norwood.wfcore.reactor.zirnox.ZirnoxDesk.*;

/** Paint, dials, chart strip and lamps of {@link ZirnoxDesk}. */
public final class ZirnoxDeskPainter {

    private static final String KEY = "wfcore.screen.zirnox.";
    private static final int RIGHT = 150, END = WIDTH - 8, DIAL_Y = 48, STRIP_Y = 86, STRIP = 32;
    private static final int DIAL = 23;
    private static final ResourceLocation SHEET = sheet("zirnox");

    private ZirnoxDeskPainter() {}

    /** @param trend pressure, one value a second, newest last */
    public static void paint(GuiGraphics g, int x, int y, CompoundTag data, byte[] trend) {
        float warn = data.getFloat("warn"), heat = data.getFloat("heat"), pressure = data.getFloat("pressure"), full = Math.max(1, data.getInt("capacity"));
        float[] shares = { heat, pressure, data.getInt("co2") / full }, limits = { warn, warn, 1 };
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        blit(g, SHEET, 0, 0, 0, 0, WIDTH, HEIGHT);
        bevel(g, MAP_X, MAP_Y, GRID * TILE + 8, GRID * TILE + 8, RECESS, SHADE, LIGHT);
        paper(g, RIGHT, STRIP_Y, END, STRIP_Y + STRIP);

        for (int i = 0; i < 3; i++) dial(g, dialX(i), DIAL_Y, DIAL, shares[i], limits[i], i == 2 ? data.getInt("target") / full : -1);
        strip(g, RIGHT, STRIP_Y, END, STRIP_Y + STRIP, trend, warn);

        plate(g, WIDTH / 2 - 60, 6, 120, Component.translatable("block.wfcore.zirnox"), CREAM);
        String[] values = { data.getInt("degrees") + " °C", "%.1f bar".formatted(data.getFloat("bar")), data.getInt("co2") + " mB" }, keys = { "heat", "pressure", "co2" };
        for (int i = 0; i < 3; i++) {
            write(g, Component.translatable(KEY + keys[i]), dialX(i), DIAL_Y + 8, 26, FAINT);
            plate(g, dialX(i) - 25, DIAL_Y + 24, 50, Component.literal(values[i]), shares[i] >= limits[i] && i < 2 ? ALARM : CREAM);
        }
        plate(g, RIGHT, 126, 64, Component.literal(data.getInt("output") + " EU/t"), DIGITS);
        plate(g, RIGHT, 146, 64, Component.translatable(KEY + "desk.target", data.getInt("target")), CREAM);
        lamps(g, data, heat >= warn, pressure >= warn);
        plate(g, 60, 188, WIDTH - 120, data.getInt("burst") > 0 ? Component.translatable(KEY + "bursting", data.getInt("burst")) :
                Component.translatable(KEY + "state." + data.getString("state")), colour(data.getString("state")));
        g.pose().popPose();
    }

    private static int dialX(int i) {
        return 176 + 53 * i;
    }

    private static int colour(String state) {
        return switch (state) {
            case "running" -> GREEN;
            case "scrammed" -> AMBER;
            case "unfuelled" -> DULL;
            default -> ALARM;
        };
    }

    private static void lamps(GuiGraphics g, CompoundTag data, boolean hot, boolean pressed) {
        boolean spent = false;
        for (byte rod : data.getByteArray("rods")) spent |= rod == RodHost.SPENT;
        String[] keys = { "pressure", "heat", "co2", "steam", "rod", "burst" };
        boolean[] lit = { pressed, hot, data.getInt("co2") < data.getInt("target") / 2, data.getString("state").equals("dry"), spent, data.getInt("burst") > 0 };
        for (int i = 0; i < keys.length; i++) {
            lamp(g, 8 + 50 * i, 166, Component.translatable(KEY + "desk.lamp." + keys[i]), !lit[i] ? 0 : i == 2 || i == 4 ? AMBER : ALARM);
        }
    }

    public static void socket(GuiGraphics g, int x, int y, byte share) {
        boolean flash = share == RodHost.SPENT && System.currentTimeMillis() % 1000 < 500;
        bevel(g, x, y, TILE, TILE, flash ? ALARM : SOCKET, SHADE, LIGHT);
    }

    public static void life(GuiGraphics g, int x, int y, byte share) {
        if (share < 0) return;
        float left = RodHost.left(share);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        g.fill(x + 2, y + 15, x + 16, y + 17, PLATE);
        g.fill(x + 2, y + 15, x + 2 + Math.round(14 * left), y + 16, share >= RodHost.BREEDER ? 0xFF6FB4FF : left > 0.6F ? GREEN : left > 0.3F ? AMBER : ALARM);
        g.pose().popPose();
    }
}
