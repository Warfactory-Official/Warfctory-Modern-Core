package com.norwood.wfcore.reactor.pile.client;

import com.norwood.wfcore.reactor.pile.PileContent;
import com.norwood.wfcore.reactor.pile.PileMachine;
import com.norwood.wfcore.reactor.pile.PileShape;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;

import static com.norwood.wfcore.reactor.client.DeskPaint.*;
import static com.norwood.wfcore.reactor.pile.PileDesk.*;

/** Paint of {@link com.norwood.wfcore.reactor.pile.PileDesk}. */
public final class PileDeskPainter {

    private static final String KEY = "wfcore.reactor.pile.desk.";
    private static final int BRIGHT = 0xFF85858C, DARK = 0xFF202024, WELL = 0xFF323238, OCHRE = 0xFFC99A3C, ROD_CADMIUM = 0xFF969EAC, GRAPHITE = 0xFF3C3C42, BRICKS = 0xFF6B5348, AIR_BLUE = 0xFF6FA8C4, COLD = 0xFF26262B, GLOWING = 0xFFE0482A;
    /** Dial end and marks, °C: alarm and ignition. */
    private static final float HEAT_END = 1000, HOT = 600, FIRE = 800;
    private static final int BIG = 26, SMALL = 18, LOW_AIR = 30;
    private static final ResourceLocation SHEET = sheet("pile");

    private PileDeskPainter() {}

    public static void paint(GuiGraphics g, int x, int y, PileMachine pile, int chosen) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        blit(g, SHEET, 0, 0, 0, 0, WIDTH, HEIGHT);
        if (pile.isFormed()) live(g, pile, chosen);
        g.pose().popPose();
    }

    private static void live(GuiGraphics g, PileMachine pile, int chosen) {
        int heat = pile.readout(PileMachine.HEAT), air = pile.readout(PileMachine.AIR), flux = pile.readout(PileMachine.FLUX);
        plate(g, MAP_X, 7, LEFT_WIDTH, Component.translatable(KEY + "channels"), CREAM);
        rail(g, pile, chosen);
        rods(g, pile);
        dial(g, HEAT_X, BIG_Y, BIG, heat / HEAT_END, HOT / HEAT_END, FIRE / HEAT_END, -1);
        dial(g, AIR_X, BIG_Y, BIG, air / 100F, 1, -1);
        dial(g, FLUX_X, SMALL_Y, SMALL, flux / scale(flux), 1, -1);
        label(g, "heat", HEAT_X, BIG_Y + 9, 28);
        label(g, "air", AIR_X, BIG_Y + 9, 28);
        label(g, "flux", FLUX_X, SMALL_Y + 5, 17);
        plate(g, HEAT_X - 26, BIG_Y + 29, 52, Component.literal(heat + "°C"), heat >= FIRE ? ALARM : heat >= HOT ? AMBER : CREAM);
        plate(g, AIR_X - 26, BIG_Y + 29, 52, Component.literal(air + "%"), air == 0 ? ALARM : air < LOW_AIR ? AMBER : CREAM);
        plate(g, FLUX_X - 19, SMALL_Y + 21, 38, Component.literal(Integer.toString(flux)), CREAM);
        lamps(g, pile, heat, air);
        plate(g, MAP_X, MESSAGE_Y, WIDTH - 2 * MAP_X, message(pile), colour(pile));
    }

    private static void label(GuiGraphics g, String key, int x, int y, int room) {
        write(g, Component.translatable(KEY + key), x, y, room, FAINT);
    }

    /** The front: control rods upright, air level, the channels with the rod that comes out next. */
    public static void map(GuiGraphics g, int x, int y, PileMachine pile, int chosen, int pointed) {
        PileShape shape = pile.shape();
        int tile = tile(shape), line = Math.max(2, tile / 4);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        int left = left(shape, shape.wide - 1), top = top(shape, shape.high - 1), right = left + shape.wide * tile, bottom = top + shape.high * tile;
        g.fill(left, top, right, bottom, BRICKS);
        g.fill(left + tile, top + tile, right - tile, bottom - tile, GRAPHITE);
        for (int i = 0; i < shape.wide; i++) {
            if (shape.controlled(i)) g.fill(left(shape, i) + (tile - line) / 2, top, left(shape, i) + (tile + line) / 2, bottom - tile, ROD_CADMIUM);
        }
        for (int i = 0; i < shape.high; i++) {
            if (shape.aired(i)) g.fill(left, top(shape, i) + (tile - line) / 2, right, top(shape, i) + (tile + line) / 2, AIR_BLUE);
        }
        for (int c = 0; c < shape.channels(); c++) {
            int cx = left(shape, shape.channelX(c)), cy = top(shape, shape.channelY(c)), item = pile.slotItem((c + 1) * shape.deep - 1);
            bevel(g, cx, cy, tile, tile, FastColor.ARGB32.lerp(Math.clamp(pile.getChannelHeat(c) / FIRE, 0, 1), COLD, GLOWING), DARK, BRIGHT);
            item(g, item, cx + 1, cy + 1, tile - 2);
        }
        for (int c : new int[] { pointed, chosen }) {
            if (c >= 0) g.renderOutline(left(shape, shape.channelX(c)) - 1, top(shape, shape.channelY(c)) - 1, tile + 2, tile + 2, c == chosen ? OCHRE : CREAM);
        }
        g.pose().popPose();
    }

    private static void item(GuiGraphics g, int item, int x, int y, int edge) {
        if (item == 0) return;
        float scale = Math.min(16, edge) / 16F;
        g.pose().pushPose();
        g.pose().translate(x + (edge - 16 * scale) / 2, y + (edge - 16 * scale) / 2, 0);
        g.pose().scale(scale, scale, 1);
        g.renderFakeItem(new ItemStack(BuiltInRegistries.ITEM.byId(item)), 0, 0);
        g.pose().popPose();
    }

    private static void rail(GuiGraphics g, PileMachine pile, int chosen) {
        PileShape shape = pile.shape();
        int edge = slot(shape);
        plate(g, MAP_X, TITLE_Y, LEFT_WIDTH, Component.translatable(KEY + "rail", name(shape, chosen)), CREAM);
        for (int i = 0; i < shape.deep; i++) {
            int slot = chosen * shape.deep + i, x = RAIL_X + edge * i, worn = pile.slotWear(slot);
            bevel(g, x, RAIL_Y, edge, SLOT, WELL, DARK, BRIGHT);
            item(g, pile.slotItem(slot), x + 1, RAIL_Y + 1 + (SLOT - edge) / 2, edge - 2);
            g.fill(x + 1, RAIL_Y + SLOT + 1, x + edge - 1, RAIL_Y + SLOT + 4, PLATE);
            g.fill(x + 1, RAIL_Y + SLOT + 1, x + 1 + (edge - 2) * worn / 100, RAIL_Y + SLOT + 4, worn >= 80 ? AMBER : GREEN);
        }
    }

    private static void rods(GuiGraphics g, PileMachine pile) {
        int in = 100 - pile.getRodPermille() / 10, target = 100 - pile.readout(PileMachine.TARGET), room = ROD_HEIGHT - 4;
        write(g, Component.translatable(KEY + "rods"), ROD_X + 23, ROD_Y - 12, 44, CREAM);
        bevel(g, ROD_X, ROD_Y, 16, ROD_HEIGHT, PLATE, 0x60000000, 0x40FFFFFF);
        g.fill(ROD_X + 2, ROD_Y + 2, ROD_X + 14, ROD_Y + ROD_HEIGHT - 2, WELL);
        for (int i = 1; i < 4; i++) g.fill(ROD_X + 2, ROD_Y + 2 + room * i / 4, ROD_X + 5, ROD_Y + 3 + room * i / 4, BRIGHT);
        int end = ROD_Y + 2 + room * in / 100, aim = ROD_Y + 1 + room * target / 100;
        g.fill(ROD_X + 6, ROD_Y + 2, ROD_X + 10, end, ROD_CADMIUM);
        g.fill(ROD_X + 6, ROD_Y + 2, ROD_X + 7, end, 0xFFD4D8E0);
        g.fill(ROD_X + 1, aim, ROD_X + 15, aim + 2, OCHRE);
        plate(g, ROD_X, ROD_Y + ROD_HEIGHT + 4, 46, Component.translatable(KEY + "rods_in", in), CREAM);
    }

    private static boolean holds(PileMachine pile, ItemStack rod) {
        int id = BuiltInRegistries.ITEM.getId(rod.getItem());
        for (int slot = 0; slot < pile.shape().slots(); slot++) {
            if (pile.slotItem(slot) == id) return true;
        }
        return false;
    }

    private static void lamps(GuiGraphics g, PileMachine pile, int heat, int air) {
        String[] keys = { "hot", "fire", "no_air", "no_source", "waste", "scram" };
        int[] lit = {
                heat >= HOT ? ALARM : 0,
                pile.shownStatus() == PileMachine.Status.FIRE ? ALARM : 0,
                air == 0 ? ALARM : air < LOW_AIR ? AMBER : 0,
                holds(pile, PileContent.NEUTRON_SOURCE.asStack()) ? 0 : AMBER,
                holds(pile, PileContent.WASTE.asStack()) ? AMBER : 0,
                pile.isWorkingEnabled() ? 0 : ALARM };
        for (int i = 0; i < keys.length; i++) {
            lamp(g, LAMP_X + LAMP_STEP_X * (i % 2), LAMP_Y + LAMP_STEP_Y * (i / 2), LAMP_WIDTH, Component.translatable(KEY + "lamp." + keys[i]), lit[i]);
        }
    }

    /** What the operator should do now. */
    public static Component message(PileMachine pile) {
        PileMachine.Status status = pile.shownStatus();
        int save = pile.readout(PileMachine.SAVE);
        if (status == PileMachine.Status.FIRE) {
            return save > 0 ? Component.translatable(KEY + "state.fire", save) : Component.translatable(KEY + "state.lost", pile.readout(PileMachine.COLLAPSE));
        }
        if (status == PileMachine.Status.RUNNING && pile.readout(PileMachine.AIR) == 0) return Component.translatable(KEY + "state.no_air");
        return Component.translatable(KEY + "state." + status.name().toLowerCase(java.util.Locale.ROOT));
    }

    private static int colour(PileMachine pile) {
        return switch (pile.shownStatus()) {
            case FIRE, HOT -> ALARM;
            case RUNNING -> pile.readout(PileMachine.AIR) == 0 ? ALARM : GREEN;
            case SCRAMMED -> AMBER;
            case IDLE -> DULL;
        };
    }

    public static void scram(GuiGraphics g, int x, int y, boolean armed, boolean hovered) {
        blit(g, SHEET, x, y, 320 + (armed ? 0 : 2 * SCRAM) + (hovered ? SCRAM : 0), 0, SCRAM, SCRAM);
        write(g, Component.translatable(KEY + (armed ? "scram" : "start")), x + SCRAM / 2F, y + SCRAM / 2F - (armed ? 5 : 4), 26, 0xFFFFFFFF);
    }

    private static float scale(int value) {
        float end = 100;
        for (int i = 0; end < value; i++) end *= i % 3 == 1 ? 2.5F : 2;
        return end;
    }
}
