package com.norwood.wfcore.reactor.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.screen.ScreenPages;
import org.joml.Vector3f;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;

/** Sheet metal, dials, chart strip and buttons of the reactors' own windows. */
public final class DeskPaint {

    public static final int PAINT = 0xFF8FA58C, RECESS = 0xFF6E8271, LIGHT = 0xFFB3C6AE, SHADE = 0xFF566857, PLATE = 0xFF1B1D1B, CREAM = 0xFFE8E0C8,
            SOCKET = 0xFF4A584C, INK = 0xFFC2261C, LINES = 0xFFC9D3B4, TARGET = 0xFF2A7A3A, GREEN = 0xFF7BEA7B, AMBER = 0xFFFFC23D, ALARM = 0xFFFF4A38,
            DULL = 0xFFB5AD96, FAINT = 0xFF6A6556, DIGITS = 0xFFFF7A2E;
    private static final float FROM = 0.75F * Mth.PI, SWEEP = 1.5F * Mth.PI;

    private DeskPaint() {}

    /** Dial sprites: a 56 pixel cell each, middle at 27. */
    private static final ResourceLocation DIALS = WFCore.id("textures/gui/desk/dials.png");
    private static final int[] RADII = { 21, 22, 23, 18, 26 };
    private static final Int2ObjectMap<int[]> RIMS = new Int2ObjectOpenHashMap<>();

    /** Metal and trim of a desk, from its own 512x256 sheet. */
    public static ResourceLocation sheet(String desk) {
        return WFCore.id("textures/gui/desk/" + desk + ".png");
    }

    public static void blit(GuiGraphics g, ResourceLocation sheet, int x, int y, int u, int v, int width, int height) {
        g.blit(sheet, x, y, u, v, width, height, 512, 256);
    }

    /**
     * @param radius one of {@link #RADII}
     * @param danger share the red arc starts at, 1 = none
     * @param mark   share a green pointer on the rim stands at, below 0 = none
     */
    public static void dial(GuiGraphics g, int x, int y, int radius, float share, float danger, float mark) {
        dial(g, x, y, radius, share, danger, danger, mark);
    }

    /** @param warn share an amber arc starts at, up to {@code danger} */
    public static void dial(GuiGraphics g, int x, int y, int radius, float share, float warn, float danger, float mark) {
        int cell = 0;
        while (RADII[cell] != radius) cell++;
        g.blit(DIALS, x - 27, y - 27, 56 * (cell % 4), 56 * (cell / 4), 56, 56, 256, 128);
        for (int pixel : RIMS.computeIfAbsent(radius, DeskPaint::rim)) {
            float at = (pixel & 1023) / 1000F;
            if (at < warn) continue;
            int px = x + (pixel >> 10 & 63) - 32, py = y + (pixel >> 16 & 63) - 32;
            g.fill(px, py, px + 1, py + 1, at < danger ? AMBER : INK);
        }
        for (int i = 0; i <= 10; i++) needle(g, x, y, i / 10F, radius - (i % 5 == 0 ? 7 : 5), radius - 4, false, PLATE);
        if (mark >= 0) needle(g, x, y, Math.min(1, mark), radius - 8, radius - 3, true, TARGET);
        needle(g, x, y, Mth.clamp(share, 0, 1.04F), -4, radius - 7, true, INK);
        g.fill(x - 1, y - 2, x + 2, y + 3, PLATE);
        g.fill(x - 2, y - 1, x + 3, y + 2, PLATE);
    }

    /** Pixels under a dial's coloured arcs: thousandths of the scale, then x and y from the middle plus 32. */
    private static int[] rim(int radius) {
        IntArrayList pixels = new IntArrayList();
        for (int y = -radius; y <= radius; y++) {
            for (int x = -radius; x <= radius; x++) {
                float away = Mth.sqrt(x * x + y * y), share = Mth.positiveModulo((float) Mth.atan2(y, x) - FROM, Mth.TWO_PI) / SWEEP;
                if (away > radius - 6.6F && away <= radius - 3.6F && share <= 1) pixels.add(Math.round(1000 * share) | x + 32 << 10 | y + 32 << 16);
            }
        }
        return pixels.toIntArray();
    }

    private static void needle(GuiGraphics g, int x, int y, float share, int from, int to, boolean thick, int colour) {
        float angle = FROM + SWEEP * share;
        ray(g, x, y, Mth.cos(angle), Mth.sin(angle), from, to, thick, colour);
    }

    /** One pixel per step along the longer axis; {@code thick} doubles it across. */
    public static void ray(GuiGraphics g, int x, int y, float dx, float dy, int from, int to, boolean thick, int colour) {
        boolean flat = Math.abs(dx) > Math.abs(dy);
        float along = Math.max(Math.abs(dx), Math.abs(dy));
        for (int step = Math.round(from * along), end = Math.round(to * along); step <= end; step++) {
            int px = x + Math.round(dx / along * step), py = y + Math.round(dy / along * step);
            g.fill(px, py, px + (thick && !flat ? 2 : 1), py + (thick && flat ? 2 : 1), colour);
        }
    }

    public static void paper(GuiGraphics g, int left, int top, int right, int bottom) {
        g.fill(left, top, right, bottom, PLATE);
        g.fill(left + 2, top + 2, right - 2, bottom - 2, CREAM);
    }

    /** The pen's line on {@link #paper}. {@code trend}: one value a second, newest last, 127 = full. */
    public static void strip(GuiGraphics g, int x0, int y0, int x1, int y1, byte[] trend, float warn) {
        int left = x0 + 2, right = x1 - 2, top = y0 + 2, high = y1 - y0 - 5, wide = right - left - 1;
        for (int i = 1; i < 6; i++) g.fill(right - wide * i / 6, top, right - wide * i / 6 + 1, top + high + 1, LINES);
        for (int i = 1; i < 4; i++) g.fill(left, top + high * i / 4, right, top + high * i / 4 + 1, LINES);
        int limit = top + Math.round(high * (1 - warn));
        for (int at = left; at < right; at += 6) g.fill(at, limit, Math.min(right, at + 3), limit + 1, INK);
        if (trend.length < 2) return;
        int last = -1;
        for (int at = 0; at <= wide; at++) {
            float second = trend.length - 1 - (wide - at) * (ScreenPages.TREND - 1F) / wide;
            if (second < 0) continue;
            int whole = Math.min((int) second, trend.length - 2);
            int now = top + Math.round(high * (1 - Mth.lerp(second - whole, trend[whole], trend[whole + 1]) / Byte.MAX_VALUE));
            int from = last < 0 ? now : last;
            g.fill(left + at, Math.min(now, from), left + at + 1, Math.max(now, from) + 1, INK);
            last = now;
        }
    }

    /** @param colour while it is lit, 0 = dark */
    public static void lamp(GuiGraphics g, int x, int y, Component text, int colour) {
        lamp(g, x, y, 50, text, colour);
    }

    public static void lamp(GuiGraphics g, int x, int y, int width, Component text, int colour) {
        boolean dim = System.currentTimeMillis() % 1000 >= 650;
        g.fill(x, y, x + width, y + 18, PLATE);
        bevel(g, x + 1, y + 1, width - 2, 16, colour == 0 || dim ? DULL : colour, 0x60FFFFFF, 0x50000000);
        write(g, text, x + width / 2F, y + 5, width - 6, colour == 0 ? FAINT : PLATE);
    }

    public static void button(GuiGraphics g, int x, int y, int w, int h, Component text, int colour, boolean hovered) {
        g.fill(x, y, x + w, y + h, PLATE);
        bevel(g, x + 1, y + 1, w - 2, h - 2, colour == 0 ? hovered ? 0xFFFFFFFF : CREAM : colour, 0x80FFFFFF, 0x60000000);
        write(g, text, x + w / 2F, y + h / 2F - 4, w - 6, colour == 0 ? PLATE : 0xFFFFFFFF);
    }

    public static void plate(GuiGraphics g, int x, int y, int w, Component text, int colour) {
        bevel(g, x, y, w, 12, PLATE, 0x60000000, 0x40FFFFFF);
        write(g, text, x + w / 2F, y + 2, w - 4, colour);
    }

    /** Centred, shrunk to {@code room}. */
    public static void write(GuiGraphics g, Component text, float centre, float y, int room, int colour) {
        Font font = Minecraft.getInstance().font;
        int wide = font.width(text);
        float scale = Math.min(1, room / (float) wide);
        g.pose().pushPose();
        g.pose().translate(centre - wide * scale / 2, y + 4 * (1 - scale), 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, colour, false);
        g.pose().popPose();
    }

    /** Clips to a box of the current pose until {@link GuiGraphics#disableScissor}, which itself knows no pose. */
    public static void clip(GuiGraphics g, int left, int top, int right, int bottom) {
        Vector3f low = g.pose().last().pose().transformPosition(left, top, 0, new Vector3f()), high = g.pose().last().pose().transformPosition(right, bottom, 0, new Vector3f());
        g.enableScissor(Math.round(low.x), Math.round(low.y), Math.round(high.x), Math.round(high.y));
    }

    public static void bevel(GuiGraphics g, int x, int y, int w, int h, int fill, int upper, int lower) {
        g.fill(x, y, x + w, y + h, fill);
        g.fill(x, y, x + w, y + 1, upper);
        g.fill(x, y, x + 1, y + h, upper);
        g.fill(x, y + h - 1, x + w, y + h, lower);
        g.fill(x + w - 1, y, x + w, y + h, lower);
    }
}
