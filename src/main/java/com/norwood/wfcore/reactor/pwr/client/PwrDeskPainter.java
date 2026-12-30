package com.norwood.wfcore.reactor.pwr.client;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.pwr.PwrMachine;
import com.norwood.wfcore.reactor.pwr.PwrShape;
import com.norwood.wfcore.reactor.pwr.PwrSim;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

import static com.norwood.wfcore.reactor.client.DeskPaint.*;
import static com.norwood.wfcore.reactor.pwr.PwrDesk.*;

/** Paint of {@link com.norwood.wfcore.reactor.pwr.PwrDesk}. */
public final class PwrDeskPainter {

    private static final String KEY = "wfcore.reactor.pwr.desk.";
    private static final int BRIGHT = 0xFF9A9AAA, DARK = 0xFF2C2C35, WELL = 0xFF3E3E49, OCHRE = 0xFFC99A3C, OCHRE_DARK = 0xFF7D5F25, ROD_STEEL = 0xFFAEB2BC;
    private static final int BIG = 26, SMALL = 18;
    private static final ResourceLocation SHEET = sheet("pwr");
    /** Edge below which a block's picture is not readable. */
    private static final int SHOWS_BLOCK = 11;
    /** By {@link PwrSim.Cell}. */
    private static final int[] COLOURS = { DARK, 0xFF7E9A3E, 0xFF8F959B, 0xFF727C94, 0xFFB5683F, 0xFF21808F, 0xFFF0E6A8, 0xFFC4C4C4 };
    private static final ResourceLocation[] TILES = { null, texture("fuel_top"), texture("control_top"), texture("channel_top"), texture("heatex"), texture("heatsink"),
            texture("neutron_source"), texture("reflector") };

    private PwrDeskPainter() {}

    private static ResourceLocation texture(String name) {
        return WFCore.id("textures/block/reactor/pwr_" + name + ".png");
    }

    public static void paint(GuiGraphics g, int x, int y, PwrMachine reactor, int layer) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        blit(g, SHEET, 0, 0, 0, 0, WIDTH, HEIGHT);
        if (reactor.isFormed()) live(g, reactor, layer);
        g.pose().popPose();
    }

    private static void live(GuiGraphics g, PwrMachine reactor, int layer) {
        int core = reactor.readout(PwrMachine.CORE), hull = reactor.readout(PwrMachine.HULL), warn = reactor.readout(PwrMachine.WARN),
                flux = reactor.readout(PwrMachine.FLUX), steam = reactor.readout(PwrMachine.STEAM);
        map(g, reactor, layer);
        fuel(g, reactor);
        rods(g, reactor);
        dial(g, CORE_X, BIG_Y, BIG, core / 1000F, warn / 1000F, 0.9F, -1);
        dial(g, HULL_X, BIG_Y, BIG, hull / 1000F, warn / 1000F, 0.9F, -1);
        dial(g, FLUX_X, SMALL_Y, SMALL, flux / scale(flux), 1, -1);
        dial(g, STEAM_X, SMALL_Y, SMALL, steam / scale(steam), 1, -1);
        label(g, "core", CORE_X, BIG_Y + 9, 28);
        label(g, "hull", HULL_X, BIG_Y + 9, 28);
        label(g, "flux", FLUX_X, SMALL_Y + 5, 17);
        label(g, "steam", STEAM_X, SMALL_Y + 5, 17);
        heat(g, CORE_X, core, warn);
        heat(g, HULL_X, hull, warn);
        plate(g, FLUX_X - 19, SMALL_Y + 21, 38, Component.literal(Integer.toString(flux)), CREAM);
        plate(g, STEAM_X - 19, SMALL_Y + 21, 38, Component.literal(Integer.toString(steam)), DIGITS);
        lamps(g, reactor, Math.max(core, hull), warn);
        tank(g, reactor);
        plate(g, FUEL_X, MESSAGE_Y, WIDTH - 2 * FUEL_X, message(reactor), messageColour(reactor));
    }

    private static void tank(GuiGraphics g, PwrMachine reactor) {
        int id = reactor.readout(PwrMachine.COOLANT), fill = reactor.readout(PwrMachine.FILL);
        bevel(g, TANK_X, TANK_Y, TANK_WIDTH, TANK_HEIGHT, PLATE, 0x60000000, 0x40FFFFFF);
        if (id != 0) {
            int tint = IClientFluidTypeExtensions.of(BuiltInRegistries.FLUID.byId(id)).getTintColor() | 0xFF000000;
            int room = TANK_HEIGHT - 4, high = room * fill / 1000;
            g.fill(TANK_X + 2, TANK_Y + 2 + room - high, TANK_X + TANK_WIDTH - 2, TANK_Y + 2 + room, tint);
        }
        for (int i = 1; i < 4; i++) g.fill(TANK_X + 2, TANK_Y + TANK_HEIGHT * i / 4, TANK_X + 7, TANK_Y + TANK_HEIGHT * i / 4 + 1, BRIGHT);
        plate(g, TANK_PLATE_X, SMALL_Y + 21, 38, coolant(reactor), low(reactor) || id == 0 ? ALARM : CREAM);
    }

    /** Short name of what cools. */
    public static Component coolant(PwrMachine reactor) {
        int id = reactor.readout(PwrMachine.COOLANT);
        if (id == 0) return Component.translatable("wfcore.reactor.pwr.coolant.none");
        Fluid fluid = BuiltInRegistries.FLUID.byId(id);
        ResourceLocation name = BuiltInRegistries.FLUID.getKey(fluid);
        String path = name.getPath().endsWith("water") && reactor.readout(PwrMachine.LOOP) == PwrMachine.LOOP_WATER ? "water" : name.getPath();
        return Component.translatableWithFallback("wfcore.reactor.pwr.coolant." + path, fluid.getFluidType().getDescription().getString());
    }

    private static boolean low(PwrMachine reactor) {
        return reactor.readout(PwrMachine.LOOP) == PwrMachine.LOOP_CLOSED && reactor.readout(PwrMachine.FILL) < PwrMachine.LOW_FILL;
    }

    private static void label(GuiGraphics g, String key, int x, int y, int room) {
        write(g, Component.translatable(KEY + key), x, y, room, FAINT);
    }

    private static void heat(GuiGraphics g, int x, int share, int warn) {
        plate(g, x - 26, BIG_Y + 29, 52, Component.literal("%.1f%%".formatted(share / 10.0)), share >= 900 ? ALARM : share >= warn ? AMBER : CREAM);
    }

    private static void map(GuiGraphics g, PwrMachine reactor, int layer) {
        plate(g, FUEL_X, 7, FUEL_WIDTH, Component.translatable(KEY + "layer", layer + 1, reactor.shape().insideTall()), CREAM);
        frame(g, MAP_X - 3, MAP_Y - 3, MAP_WIDTH + 5, MAP_HEIGHT + 5);
        float power = (float) (1 - Math.exp(-reactor.readout(PwrMachine.HEAT) / 3000.0));
        int hot = Math.clamp(reactor.readout(PwrMachine.CORE), 0, 1000), in = reactor.readout(PwrMachine.ROD);
        int glow = FastColor.ARGB32.color((int) (150 * power), 90 + 165 * hot / 1000, 230 - 150 * hot / 1000, 90 - 60 * hot / 1000);
        PwrShape shape = reactor.shape();
        int edge = tile(shape) - 1, rim = edge < SHOWS_BLOCK ? 1 : 3 * edge / 16, bar = Math.max(2, edge / 4), side = (edge - bar) / 2;
        for (int x = 0; x < shape.insideWide(); x++) {
            for (int z = 0; z < shape.insideDeep(); z++) {
                PwrSim.Cell cell = reactor.core(x, layer, z);
                int left = left(shape, x), top = top(shape, z);
                if (edge < SHOWS_BLOCK || cell == PwrSim.Cell.EMPTY) g.fill(left, top, left + edge, top + edge, COLOURS[cell.ordinal()]);
                else g.blit(TILES[cell.ordinal()], left, top, edge, edge, 0, 0, 16, 16, 16, 16);
                if (cell == PwrSim.Cell.FUEL) g.fill(left + rim, top + rim, left + edge - rim, top + edge - rim, glow);
                if (cell != PwrSim.Cell.CONTROL) continue;
                g.fill(left + side - 1, top + 1, left + side + bar + 1, top + edge - 1, PLATE);
                g.fill(left + side, top + 2, left + side + bar, top + 2 + Math.round((edge - 4) * in / 100F), AMBER);
            }
        }
    }

    public static void point(GuiGraphics g, int x, int y, int edge) {
        g.renderOutline(x - 1, y - 1, edge + 2, edge + 2, 0xFFFFFFFF);
    }

    public static void tab(GuiGraphics g, int x, int y, int w, int h, int number, boolean chosen, boolean hovered) {
        Component text = Component.literal(Integer.toString(number));
        if (w >= 14) {
            button(g, x, y, w, h, text, chosen ? TARGET : 0, hovered);
            return;
        }
        bevel(g, x, y, w, h, chosen ? TARGET : hovered ? 0xFFFFFFFF : CREAM, 0x80FFFFFF, 0x60000000);
        write(g, text, x + w / 2F, y + h / 2F - 4, w - 1, chosen ? 0xFFFFFFFF : PLATE);
    }

    private static void fuel(GuiGraphics g, PwrMachine reactor) {
        frame(g, FUEL_X, FUEL_Y, FUEL_WIDTH, FUEL_HEIGHT);
        int burning = reactor.readout(PwrMachine.BURNING), left = reactor.readout(PwrMachine.LEFT);
        bevel(g, FUEL_X + 5, FUEL_Y + 5, 32, 32, DARK, 0x60000000, 0x40FFFFFF);
        if (burning != 0) {
            g.pose().pushPose();
            g.pose().translate(FUEL_X + 5, FUEL_Y + 5, 0);
            g.pose().scale(2, 2, 1);
            g.renderFakeItem(new ItemStack(BuiltInRegistries.ITEM.byId(burning)), 0, 0);
            g.pose().popPose();
        }
        write(g, Component.translatable(KEY + "loaded", reactor.readout(PwrMachine.LOADED), reactor.readout(PwrMachine.RODS)), FUEL_X + 81, FUEL_Y + 8, 78, CREAM);
        g.fill(FUEL_X + 42, FUEL_Y + 22, FUEL_X + 120, FUEL_Y + 30, PLATE);
        g.fill(FUEL_X + 43, FUEL_Y + 23, FUEL_X + 43 + 76 * left / 1000, FUEL_Y + 29, left < 100 ? AMBER : GREEN);
        write(g, Component.translatable(KEY + "fuel"), FUEL_X + 37, FUEL_Y + 43, 60, CREAM);
    }

    private static void rods(GuiGraphics g, PwrMachine reactor) {
        int in = reactor.readout(PwrMachine.ROD), target = reactor.readout(PwrMachine.TARGET), room = ROD_HEIGHT - 4;
        write(g, Component.translatable(KEY + "rods"), ROD_X + 23, ROD_Y - 12, 44, CREAM);
        bevel(g, ROD_X, ROD_Y, 16, ROD_HEIGHT, PLATE, 0x60000000, 0x40FFFFFF);
        g.fill(ROD_X + 2, ROD_Y + 2, ROD_X + 14, ROD_Y + ROD_HEIGHT - 2, WELL);
        for (int i = 1; i < 4; i++) g.fill(ROD_X + 2, ROD_Y + 2 + room * i / 4, ROD_X + 5, ROD_Y + 3 + room * i / 4, BRIGHT);
        int end = ROD_Y + 2 + room * in / 100, aim = ROD_Y + 1 + room * target / 100;
        g.fill(ROD_X + 6, ROD_Y + 2, ROD_X + 10, end, ROD_STEEL);
        g.fill(ROD_X + 6, ROD_Y + 2, ROD_X + 7, end, 0xFFE4E6EA);
        g.fill(ROD_X + 1, aim, ROD_X + 15, aim + 2, OCHRE);
        plate(g, ROD_X, ROD_Y + ROD_HEIGHT + 4, 46, Component.translatable(KEY + "rods_in", in), reactor.readout(PwrMachine.COVERAGE) < 100 ? ALARM : CREAM);
    }

    private static void lamps(GuiGraphics g, PwrMachine reactor, int hottest, int warn) {
        PwrMachine.Status status = reactor.status();
        String[] keys = { "hot", "no_cooling", "no_fuel", "few_rods", "venting", "scram" };
        int[] lit = {
                hottest >= warn ? ALARM : 0,
                reactor.readout(PwrMachine.STARVED) > 0 ? ALARM : 0,
                status == PwrMachine.Status.NO_FUEL ? AMBER : 0,
                reactor.readout(PwrMachine.RODS) > 0 && reactor.readout(PwrMachine.COVERAGE) < 100 ? AMBER : 0,
                reactor.readout(PwrMachine.VENTING) > 0 ? AMBER : 0,
                reactor.isWorkingEnabled() ? 0 : ALARM };
        for (int i = 0; i < keys.length; i++) {
            lamp(g, LAMP_X + LAMP_STEP_X * (i % 2), LAMP_Y + LAMP_STEP_Y * (i / 2), LAMP_WIDTH, Component.translatable(KEY + "lamp." + keys[i]), lit[i]);
        }
    }

    /** What the operator should do now. */
    public static Component message(PwrMachine reactor) {
        int seconds = reactor.readout(PwrMachine.MELTS_IN);
        if (hot(reactor)) {
            return seconds < 0 ? Component.translatable(KEY + "state.hot") :
                    Component.translatable(KEY + (reactor.isWorkingEnabled() ? "state.melting" : "state.melting_scrammed"), seconds);
        }
        if (reactor.readout(PwrMachine.LOOP) == PwrMachine.LOOP_DRAINING) return Component.translatable(KEY + "state.draining");
        if (low(reactor)) return Component.translatable(KEY + "state.coolant_low", reactor.readout(PwrMachine.FILL) / 10);
        if (reactor.readout(PwrMachine.STARVED) > 0) return Component.translatable(KEY + "state.no_cooling");
        if (reactor.status() == PwrMachine.Status.RUNNING && reactor.readout(PwrMachine.COVERAGE) < 100) {
            return Component.translatable(KEY + "state.few_rods", reactor.readout(PwrMachine.COVERAGE));
        }
        return Component.translatable("wfcore.reactor.pwr.status." + reactor.status().ordinal());
    }

    private static boolean hot(PwrMachine reactor) {
        return Math.max(reactor.readout(PwrMachine.CORE), reactor.readout(PwrMachine.HULL)) >= reactor.readout(PwrMachine.WARN);
    }

    private static int messageColour(PwrMachine reactor) {
        if (hot(reactor) || reactor.readout(PwrMachine.STARVED) > 0) return ALARM;
        if (low(reactor) || reactor.readout(PwrMachine.LOOP) == PwrMachine.LOOP_DRAINING) return AMBER;
        return switch (reactor.status()) {
            case RUNNING -> reactor.readout(PwrMachine.COVERAGE) < 100 ? AMBER : GREEN;
            case IDLE -> DULL;
            default -> AMBER;
        };
    }

    public static void scram(GuiGraphics g, int x, int y, boolean armed, boolean hovered) {
        blit(g, SHEET, x, y, 320 + (armed ? 0 : 2 * SCRAM) + (hovered ? SCRAM : 0), 0, SCRAM, SCRAM);
        write(g, Component.translatable(KEY + (armed ? "scram" : "start")), x + SCRAM / 2F, y + SCRAM / 2F - (armed ? 5 : 4), 26, 0xFFFFFFFF);
    }

    private static void frame(GuiGraphics g, int x, int y, int w, int h) {
        bevel(g, x, y, w, h, WELL, DARK, BRIGHT);
        g.renderOutline(x + 1, y + 1, w - 2, h - 2, OCHRE_DARK);
    }

    /** End of a dial that shows {@code value}: 1, 2 or 5 times a power of ten, from 100. */
    private static float scale(int value) {
        float end = 100;
        for (int i = 0; end < value; i++) end *= i % 3 == 1 ? 2.5F : 2;
        return end;
    }
}
