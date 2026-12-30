package com.norwood.wfcore.power.desk;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import com.mojang.math.Axis;

import static com.norwood.wfcore.power.desk.MotorDesk.*;
import static com.norwood.wfcore.reactor.client.DeskPaint.*;

/** Client half of {@link MotorDesk}, and what machines put on its side panel. */
public final class MotorDeskPainter {

    private static final int DIAL_Y = 44, RADIUS = 22, LAMPS = 134, STATUS = 155;
    private static final ResourceLocation SHEET = sheet("motor");

    private MotorDeskPainter() {}

    static int dialX(int i) {
        return MAIN + 26 + 54 * i;
    }

    static void paint(GuiGraphics g, int x, int y, MotorDesk desk) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        blit(g, SHEET, 0, 0, 0, 0, WIDTH, HEIGHT);
        bevel(g, SIDE_X, SIDE_Y, SIDE_WIDTH, SIDE_HEIGHT, RECESS, SHADE, LIGHT);
        for (int i = 0; i < desk.dials.size(); i++) {
            Dial dial = desk.dials.get(i);
            dial(g, dialX(i), DIAL_Y, RADIUS, (float) dial.share().getAsDouble(), (float) dial.danger().getAsDouble(), (float) dial.mark().getAsDouble());
        }
        plate(g, WIDTH / 2 - 70, 5, 140, desk.title, CREAM);
        for (int i = 0; i < desk.dials.size(); i++) {
            Dial dial = desk.dials.get(i);
            write(g, label("dial." + dial.key()), dialX(i), DIAL_Y + 8, 25, FAINT);
            plate(g, dialX(i) - 26, 69, 52, Component.literal(dial.value().get()), dial.share().getAsDouble() >= dial.danger().getAsDouble() ? ALARM : CREAM);
        }
        plate(g, MAIN, 84, 60, desk.output.get(), DIGITS);
        plate(g, MAIN + 63, 84, ROOM - 63, desk.fuel.get(), CREAM);
        int width = (WIDTH - 16) / Math.max(1, desk.lamps.size());
        for (int i = 0; i < desk.lamps.size(); i++) {
            Lamp lamp = desk.lamps.get(i);
            lamp(g, 8 + width * i, LAMPS, width, label("lamp." + lamp.key()), lamp.lit().getAsBoolean() ? lamp.colour() : 0);
        }
        plate(g, 24, STATUS, WIDTH - 48, desk.status.get(), CREAM);
        g.pose().popPose();
    }

    public static void caption(GuiGraphics g, int x, int y, int width, Component text) {
        write(g, text, x + width / 2F, y, width, PLATE);
    }

    /**
     * What flows against what the rotor wants, 1 = the middle of the scale.
     *
     * @param slack share either side that costs nothing
     */
    public static void flow(GuiGraphics g, int x, int y, int width, int height, double share, double slack) {
        g.fill(x, y, x + width, y + height, PLATE);
        g.fill(x + 1, y + 1, x + width - 1, y + height - 1, CREAM);
        float middle = x + width / 2F, half = width / 2F - 1;
        int band = Math.max(1, Math.round((float) Math.min(1, slack) * half));
        g.fill(Math.round(middle) - band, y + 1, Math.round(middle) + band, y + height - 1, 0xFF7FBF7A);
        int at = Math.round(middle - half + (float) Mth.clamp(share, 0, 2) * half);
        g.fill(Math.max(x + 1, at - 1), y, Math.min(x + width - 1, at + 1), y + height, INK);
    }

    /** @param wear percent; below 0 = no cylinder, below -1 = blown out */
    public static void cylinder(GuiGraphics g, int x, int y, int width, int height, ItemStack set, boolean left, int wear, boolean hovered) {
        boolean flash = wear < -1 && System.currentTimeMillis() % 1000 < 500;
        bevel(g, x, y, width, height, flash ? ALARM : SOCKET, SHADE, LIGHT);
        if (hovered) g.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0x50FFFFFF);
        if (wear < 0) return;
        float size = Math.min(width - 5, 2 * height);
        g.pose().pushPose();
        g.pose().translate(x + (width - 4) / 2F, y + height / 2F, 0);
        g.pose().scale(size / 16, size / 16, 1);
        g.pose().mulPose(Axis.ZP.rotationDegrees(left ? -90 : 90));
        g.renderItem(set, -8, -8);
        g.pose().popPose();
        float life = 1 - Math.min(100, wear) / 100F;
        int full = height - 4;
        g.fill(x + width - 4, y + 2, x + width - 2, y + 2 + full, PLATE);
        g.fill(x + width - 4, y + 2 + full - Math.round(full * life), x + width - 2, y + 2 + full, life > 0.5F ? GREEN : life > 0.2F ? AMBER : ALARM);
    }

    public static void shaft(GuiGraphics g, int x, int y, int height) {
        bevel(g, x, y, 6, height, 0xFF8C9094, 0xFFC4C8CC, 0xFF55585C);
    }
}
