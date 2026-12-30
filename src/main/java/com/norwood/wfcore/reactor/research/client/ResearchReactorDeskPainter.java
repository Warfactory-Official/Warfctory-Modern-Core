package com.norwood.wfcore.reactor.research.client;

import com.norwood.wfcore.reactor.research.ResearchReactorContent;
import com.norwood.wfcore.reactor.research.ResearchReactorMachine;
import com.norwood.wfcore.reactor.research.ResearchReactorMachine.Status;
import com.norwood.wfcore.reactor.research.ResearchReactorSim;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import static com.norwood.wfcore.reactor.client.DeskPaint.*;
import static com.norwood.wfcore.reactor.research.ResearchReactorDesk.*;
import static com.norwood.wfcore.reactor.research.ResearchReactorMachine.*;

/** Paint of {@link com.norwood.wfcore.reactor.research.ResearchReactorDesk}. */
public final class ResearchReactorDeskPainter {

    private static final String KEY = "wfcore.reactor.research.desk.";
    private static final int BRIGHT = 0xFF8FB4C8, DARK = 0xFF14222C, WELL = 0xFF1D3340, OCHRE = 0xFFC99A3C, ROD_CADMIUM = 0xFF969EAC;
    private static final int GLOW = 0x46C8FF, BIG = 26, SMALL = 18, LOW_WATER = 8;
    private static final float HOT = 0.8F, GLOW_FLUX = 400;
    private static final ResourceLocation SHEET = sheet("research");

    private ResearchReactorDeskPainter() {}

    public static void paint(GuiGraphics g, int x, int y, ResearchReactorMachine reactor) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        blit(g, SHEET, 0, 0, 0, 0, WIDTH, HEIGHT);
        int heat = reactor.readout(HEAT), water = reactor.readout(WATER), flux = reactor.readout(FLUX);
        float hot = heat / (float) Math.max(1, reactor.readout(MELTS_AT));
        plate(g, MAP_X, 7, LEFT_WIDTH - 1, Component.translatable(KEY + "core"), CREAM);
        int shine = (int) (150 * Mth.clamp(flux / GLOW_FLUX, 0, 1)) << 24 | GLOW;
        for (int i = 0; i < ResearchReactorSim.PLATES; i++) {
            slot(g, reactor, i, left(i), top(i), TILE, shine);
            bar(g, left(i) + 4, top(i) + 26, TILE - 8, reactor.slotItem(i) == 0 ? 0 : 100 - reactor.slotWear(i), GREEN);
        }
        capsules(g, reactor);
        rods(g, reactor);
        dial(g, HEAT_X, BIG_Y, BIG, hot, HOT, -1);
        dial(g, WATER_X, BIG_Y, BIG, water / (float) MOST_WATER, 1, LOW_WATER / (float) MOST_WATER);
        float end = 100;
        for (int i = 0; end < flux; i++) end *= i % 3 == 1 ? 2.5F : 2;
        dial(g, FLUX_X, SMALL_Y, SMALL, flux / end, 1, -1);
        write(g, Component.translatable(KEY + "heat"), HEAT_X, BIG_Y + 9, 28, FAINT);
        write(g, Component.translatable(KEY + "water"), WATER_X, BIG_Y + 9, 28, FAINT);
        write(g, Component.translatable(KEY + "flux"), FLUX_X, SMALL_Y + 5, 17, FAINT);
        plate(g, HEAT_X - 26, BIG_Y + 29, 52, Component.literal(heat + "°C"), hot >= HOT ? ALARM : CREAM);
        plate(g, WATER_X - 26, BIG_Y + 29, 52, Component.literal(water + "/" + MOST_WATER), water == 0 ? ALARM : water < LOW_WATER ? AMBER : CREAM);
        plate(g, FLUX_X - 19, SMALL_Y + 21, 38, Component.literal(Integer.toString(flux)), CREAM);
        lamps(g, reactor, hot, water);
        plate(g, MAP_X, MESSAGE_Y, WIDTH - 2 * MAP_X, message(reactor), colour(reactor));
        g.pose().popPose();
    }

    private static void slot(GuiGraphics g, ResearchReactorMachine reactor, int slot, int x, int y, int height, int shine) {
        bevel(g, x, y, TILE, height, WELL, DARK, BRIGHT);
        int item = reactor.slotItem(slot);
        if (item == 0) return;
        g.fill(x + 1, y + 1, x + TILE - 1, y + height - 1, shine);
        g.renderFakeItem(new ItemStack(BuiltInRegistries.ITEM.byId(item)), x + 8, y + 6);
    }

    private static void bar(GuiGraphics g, int x, int y, int width, int percent, int colour) {
        g.fill(x, y, x + width, y + 3, PLATE);
        g.fill(x, y, x + width * Math.min(100, percent) / 100, y + 3, colour);
    }

    private static void capsules(GuiGraphics g, ResearchReactorMachine reactor) {
        plate(g, MAP_X, CAPSULE_TITLE_Y, LEFT_WIDTH - 1, Component.translatable(KEY + "capsules"), CREAM);
        for (int i = 0; i < CAPSULES; i++) {
            int slot = ResearchReactorSim.PLATES + i, x = MAP_X + TILE * i, dose = reactor.slotWear(slot), left = reactor.secondsLeft(i);
            slot(g, reactor, slot, x, CAPSULE_Y, CAPSULE_HEIGHT, 0);
            if (reactor.slotItem(slot) == 0) continue;
            boolean done = dose >= 100;
            bar(g, x + 4, CAPSULE_Y + 26, TILE - 8, dose, done ? AMBER : GREEN);
            write(g, done ? Component.translatable(KEY + "done") : Component.literal(left < 0 ? dose + "%" : time(left)), x + TILE / 2F, CAPSULE_Y + 33, TILE - 4, done ? AMBER : CREAM);
        }
    }

    private static void rods(GuiGraphics g, ResearchReactorMachine reactor) {
        int out = reactor.readout(ROD), target = reactor.readout(ResearchReactorMachine.TARGET), room = ROD_HEIGHT - 4;
        write(g, Component.translatable(KEY + "rods"), ROD_X + 23, ROD_Y - 12, 44, CREAM);
        bevel(g, ROD_X, ROD_Y, 16, ROD_HEIGHT, PLATE, 0x60000000, 0x40FFFFFF);
        g.fill(ROD_X + 2, ROD_Y + 2, ROD_X + 14, ROD_Y + ROD_HEIGHT - 2, WELL);
        for (int i = 1; i < 4; i++) g.fill(ROD_X + 2, ROD_Y + 2 + room * i / 4, ROD_X + 5, ROD_Y + 3 + room * i / 4, BRIGHT);
        int end = ROD_Y + 2 + room * (100 - out) / 100, aim = ROD_Y + 1 + room * (100 - target) / 100;
        g.fill(ROD_X + 6, ROD_Y + 2, ROD_X + 10, end, ROD_CADMIUM);
        g.fill(ROD_X + 6, ROD_Y + 2, ROD_X + 7, end, 0xFFD4D8E0);
        g.fill(ROD_X + 1, aim, ROD_X + 15, aim + 2, OCHRE);
        plate(g, ROD_X, ROD_Y + ROD_HEIGHT + 4, 46, Component.translatable(KEY + "rods_out", out), CREAM);
    }

    private static boolean holds(ResearchReactorMachine reactor, ItemStack item, int from, int to) {
        int id = BuiltInRegistries.ITEM.getId(item.getItem());
        for (int slot = from; slot < to; slot++) if (reactor.slotItem(slot) == id) return true;
        return false;
    }

    private static boolean source(ResearchReactorMachine reactor) {
        return holds(reactor, ResearchReactorContent.PLATE_SOURCE.asStack(), 0, ResearchReactorSim.PLATES);
    }

    private static boolean done(ResearchReactorMachine reactor) {
        for (int i = 0; i < CAPSULES; i++) if (reactor.slotWear(ResearchReactorSim.PLATES + i) >= 100) return true;
        return false;
    }

    private static void lamps(GuiGraphics g, ResearchReactorMachine reactor, float hot, int water) {
        String[] keys = { "hot", "low_water", "no_source", "spent", "done", "scram" };
        int[] lit = {
                hot >= HOT ? ALARM : 0,
                water == 0 ? ALARM : water < LOW_WATER ? AMBER : 0,
                source(reactor) ? 0 : AMBER,
                holds(reactor, ResearchReactorContent.PLATE_SPENT.asStack(), 0, ResearchReactorSim.PLATES) ? AMBER : 0,
                done(reactor) ? AMBER : 0,
                reactor.isWorkingEnabled() ? 0 : ALARM };
        for (int i = 0; i < keys.length; i++) {
            lamp(g, LAMP_X + LAMP_STEP_X * (i % 2), LAMP_Y + LAMP_STEP_Y * (i / 2), LAMP_WIDTH, Component.translatable(KEY + "lamp." + keys[i]), lit[i]);
        }
    }

    /** What the operator should do now. */
    public static Component message(ResearchReactorMachine reactor) {
        Status status = reactor.shownStatus();
        String state = switch (status) {
            case HOT -> "hot";
            case SCRAMMED -> "scrammed";
            case RUNNING -> reactor.readout(WATER) == 0 ? "dry" : done(reactor) ? "done" : "running";
            case IDLE -> {
                boolean empty = true;
                for (int i = 0; i < ResearchReactorSim.PLATES; i++) empty &= reactor.slotItem(i) == 0;
                yield empty ? "no_fuel" : !source(reactor) ? "no_source" : reactor.readout(ResearchReactorMachine.TARGET) == 0 ? "rods" : "idle";
            }
        };
        return Component.translatable(KEY + "state." + state);
    }

    private static int colour(ResearchReactorMachine reactor) {
        return switch (reactor.shownStatus()) {
            case HOT -> ALARM;
            case RUNNING -> reactor.readout(WATER) == 0 ? ALARM : done(reactor) ? AMBER : GREEN;
            case SCRAMMED -> AMBER;
            case IDLE -> DULL;
        };
    }

    public static void scram(GuiGraphics g, int x, int y, boolean armed, boolean hovered) {
        blit(g, SHEET, x, y, 320 + (armed ? 0 : 2 * SCRAM) + (hovered ? SCRAM : 0), 0, SCRAM, SCRAM);
        write(g, Component.translatable(KEY + (armed ? "scram" : "start")), x + SCRAM / 2F, y + SCRAM / 2F - (armed ? 5 : 4), 26, 0xFFFFFFFF);
    }
}
