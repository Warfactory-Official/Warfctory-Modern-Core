package com.norwood.wfcore.reactor.pwr;

import com.norwood.wfcore.reactor.client.DeskPaint;
import com.norwood.wfcore.reactor.pwr.client.PwrDeskPainter;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.value.sync.InteractionSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** The reactor's own window: the core layer by layer, gauges, lamps, rod drive, fuel and SCRAM. */
public final class PwrDesk {

    public static final int WIDTH = 316, HEIGHT = 212;
    public static final int MAP_X = 11, MAP_Y = 23, MAP_WIDTH = 119, MAP_HEIGHT = 85, TILE = 17, LAYER_Y = 113, FUEL_X = 8, FUEL_Y = 132, FUEL_WIDTH = 125, FUEL_HEIGHT = 58;
    public static final int CORE_X = 168, HULL_X = 226, BIG_Y = 34, FLUX_X = 160, STEAM_X = 201, SMALL_Y = 100, LAMP_X = 139, LAMP_Y = 136, LAMP_WIDTH = 39,
            LAMP_STEP_X = 41, LAMP_STEP_Y = 19;
    public static final int ROD_X = 263, ROD_Y = 21, ROD_HEIGHT = 82, SCRAM_X = 266, SCRAM_Y = 143, SCRAM = 40, MESSAGE_Y = 195;
    public static final int TANK_X = 232, TANK_Y = 82, TANK_WIDTH = 24, TANK_HEIGHT = 36, TANK_PLATE_X = 225;
    private static final int[] STEPS = { -10, -1, 1, 10 };
    private static final String KEY = "wfcore.reactor.pwr.desk.";
    private static final String[] BLOCKS = { "", "pwr_fuel_channel", "pwr_control_channel", "pwr_coolant_channel", "pwr_heat_exchanger", "pwr_heat_sink",
            "pwr_neutron_source", "pwr_reflector" };

    private PwrDesk() {}

    /** Edge of a cell on the map with the gap to the next. */
    public static int tile(PwrShape shape) {
        return Math.min(TILE, Math.min(MAP_WIDTH / shape.insideWide(), MAP_HEIGHT / shape.insideDeep()));
    }

    /** Left edge of core column {@code x}: the map is seen from the controller. */
    public static int left(PwrShape shape, int x) {
        int tile = tile(shape);
        return MAP_X + (MAP_WIDTH - shape.insideWide() * tile) / 2 + (shape.insideWide() - 1 - x) * tile;
    }

    public static int top(PwrShape shape, int z) {
        int tile = tile(shape);
        return MAP_Y + (MAP_HEIGHT - shape.insideDeep() * tile) / 2 + (shape.insideDeep() - 1 - z) * tile;
    }

    /** Width of a layer's button. */
    private static int tab(PwrShape shape) {
        return Math.min(24, (MAP_WIDTH + 1) / shape.insideTall());
    }

    /** The vessel may be rebuilt lower while its window is open. */
    private static int chosen(PwrMachine reactor, int[] layer) {
        return Math.min(layer[0], reactor.shape().insideTall() - 1);
    }

    static ParentWidget<?> build(PwrMachine reactor, PanelSyncManager sync) {
        int[] layer = { reactor.shape().insideTall() / 2 };
        ParentWidget<?> desk = new ParentWidget<>().size(WIDTH, HEIGHT)
                .background((ctx, x, y, w, h, theme) -> PwrDeskPainter.paint(ctx.getGraphics(), x, y, reactor, chosen(reactor, layer)));
        ParentWidget<?> live = new ParentWidget<>().size(WIDTH, HEIGHT);
        map(live, reactor, layer);
        gauges(live, reactor);
        for (int i = 0; i < STEPS.length; i++) {
            int step = STEPS[i];
            live.child(button(reactor, sync, "rods" + i, 27, 17, machine -> machine.moveRods(step)).pos(ROD_X + 19, ROD_Y + 21 * i)
                    .tooltipDynamic(tip -> tip.addLine(Text.of(Component.translatable(KEY + (step < 0 ? "tip.out" : "tip.in"), Math.abs(step))))));
        }
        ButtonWidget<?> tank = press(reactor, sync, "drain", PwrMachine::toggleDrain);
        live.child(tank.size(TANK_WIDTH, TANK_HEIGHT).pos(TANK_X, TANK_Y)
                .background((ctx, x, y, w, h, theme) -> {})
                .tooltipDynamic(tip -> {
                    tip.addLine(Text.of(Component.translatable(KEY + "tip.coolant", PwrDeskPainter.coolant(reactor),
                            percent(reactor.readout(PwrMachine.FILL)))));
                    if (reactor.readout(PwrMachine.LOOP) != PwrMachine.LOOP_WATER) tip.addLine(Text.lang(KEY + "tip.drain"));
                }).tooltipAutoUpdate(true));
        live.child(button(reactor, sync, "eject", 50, 14, PwrMachine::eject).pos(FUEL_X + FUEL_WIDTH - 54, FUEL_Y + 39)
                .tooltipDynamic(tip -> tip.addLine(Text.lang(KEY + "tip.eject"))));
        ButtonWidget<?> scram = press(reactor, sync, "scram", PwrMachine::hitScram);
        live.child(scram.size(SCRAM).pos(SCRAM_X, SCRAM_Y)
                .background((ctx, x, y, w, h, theme) -> PwrDeskPainter.scram(ctx.getGraphics(), x, y, reactor.isWorkingEnabled(), scram.isHovering()))
                .tooltipDynamic(tip -> tip.addLine(Text.lang(KEY + (reactor.isWorkingEnabled() ? "tip.scram" : "tip.start"))))
                .tooltipAutoUpdate(true));
        return desk.child(live.setEnabledIf(widget -> reactor.isFormed()));
    }

    private static void map(ParentWidget<?> desk, PwrMachine reactor, int[] layer) {
        int[] pointed = { -1, -1, -1 };
        ParentWidget<?> cells = hover(MAP_X, MAP_Y, MAP_WIDTH, MAP_HEIGHT);
        desk.child(cells.background((ctx, x, y, w, h, theme) -> {
            PwrShape shape = reactor.shape();
            int tile = tile(shape), column = Math.floorDiv(ctx.getMouseX() - x + MAP_X - left(shape, shape.insideWide() - 1), tile),
                    row = Math.floorDiv(ctx.getMouseY() - y + MAP_Y - top(shape, shape.insideDeep() - 1), tile);
            boolean over = cells.isHovering() && column >= 0 && column < shape.insideWide() && row >= 0 && row < shape.insideDeep();
            pointed[0] = over ? shape.insideWide() - 1 - column : -1;
            pointed[1] = over ? shape.insideDeep() - 1 - row : -1;
            if (over) PwrDeskPainter.point(ctx.getGraphics(), x - MAP_X + left(shape, pointed[0]), y - MAP_Y + top(shape, pointed[1]), tile - 1);
        }).tooltipDynamic(tip -> {
            if (pointed[0] < 0) {
                tip.addLine(Text.lang(KEY + "tip.map"));
                return;
            }
            PwrSim.Cell cell = reactor.core(pointed[0], chosen(reactor, layer), pointed[1]);
            tip.addLine(Text.lang(cell == PwrSim.Cell.EMPTY ? KEY + "tip.empty" : "block.wfcore." + BLOCKS[cell.ordinal()]));
        }).tooltipAutoUpdate(true));
        ButtonWidget<?> tabs = new ButtonWidget<>().disableHoverThemeBackground(true).onMousePressed((ctx, mouse) -> {
            if (pointed[2] < 0) return false;
            layer[0] = pointed[2];
            return true;
        });
        desk.child(tabs.size(MAP_WIDTH + 1, 14).pos(MAP_X - 1, LAYER_Y).background((ctx, x, y, w, h, theme) -> {
            int tall = reactor.shape().insideTall(), wide = tab(reactor.shape()), over = Math.floorDiv(ctx.getMouseX() - x, wide);
            pointed[2] = tabs.isHovering() && over >= 0 && over < tall ? over : -1;
            for (int i = 0; i < tall; i++) {
                PwrDeskPainter.tab(ctx.getGraphics(), x + wide * i, y, wide - 1, h, i + 1, chosen(reactor, layer) == i, pointed[2] == i);
            }
        }).tooltipDynamic(tip -> {
            if (pointed[2] >= 0) tip.addLine(Text.of(Component.translatable(KEY + "tip.layer", pointed[2] + 1)));
        }).tooltipAutoUpdate(true));
    }

    private static void gauges(ParentWidget<?> desk, PwrMachine reactor) {
        desk.child(gauge(CORE_X - 26, BIG_Y - 26, 52, 68, () -> Component.translatable(KEY + "tip.core", percent(reactor.readout(PwrMachine.CORE)),
                percent(reactor.readout(PwrMachine.WARN)), reactor.readout(PwrMachine.EXCHANGERS), reactor.readout(PwrMachine.SINKS))));
        desk.child(gauge(HULL_X - 26, BIG_Y - 26, 52, 68, () -> Component.translatable(KEY + "tip.hull", percent(reactor.readout(PwrMachine.HULL)),
                percent(reactor.readout(PwrMachine.WARN)), reactor.readout(PwrMachine.CHANNELS))));
        desk.child(gauge(FLUX_X - 19, SMALL_Y - 18, 38, 51, () -> Component.translatable(KEY + "tip.flux", reactor.readout(PwrMachine.FLUX),
                reactor.readout(PwrMachine.OPEN), reactor.readout(PwrMachine.CONTROLLED))));
        desk.child(gauge(STEAM_X - 19, SMALL_Y - 18, 38, 51, () -> Component.translatable(KEY + "tip.steam", reactor.readout(PwrMachine.STEAM),
                reactor.readout(PwrMachine.HEAT))));
        desk.child(gauge(ROD_X, ROD_Y, 16, ROD_HEIGHT, () -> Component.translatable(KEY + "tip.rods", reactor.readout(PwrMachine.ROD),
                reactor.readout(PwrMachine.TARGET), reactor.readout(PwrMachine.COVERAGE))));
        desk.child(gauge(LAMP_X, LAMP_Y, LAMP_STEP_X + LAMP_WIDTH, 3 * LAMP_STEP_Y, () -> PwrDeskPainter.message(reactor)));
        desk.child(gauge(FUEL_X, FUEL_Y, FUEL_WIDTH, 38, () -> {
            int burning = reactor.readout(PwrMachine.BURNING);
            return burning == 0 ? Component.translatable(KEY + "tip.no_fuel") : Component.translatable(KEY + "tip.fuel",
                    BuiltInRegistries.ITEM.byId(burning).getDescription(), percent(reactor.readout(PwrMachine.LEFT)));
        }));
    }

    private static ParentWidget<?> hover(int x, int y, int width, int height) {
        return new ParentWidget<>().size(width, height).pos(x, y);
    }

    private static ParentWidget<?> gauge(int x, int y, int width, int height, Supplier<Component> tip) {
        return hover(x, y, width, height).tooltipDynamic(lines -> {
            for (String line : tip.get().getString().split("\n")) lines.addLine(Text.of(Component.literal(line)));
        }).tooltipAutoUpdate(true);
    }

    private static ButtonWidget<?> button(PwrMachine reactor, PanelSyncManager sync, String key, int width, int height, Consumer<PwrMachine> action) {
        ButtonWidget<?> button = press(reactor, sync, key, action);
        return button.size(width, height).background((ctx, x, y, w, h, theme) -> DeskPaint.button(ctx.getGraphics(), x, y, w, h,
                Component.translatable(KEY + key), 0, button.isHovering()));
    }

    private static ButtonWidget<?> press(PwrMachine reactor, PanelSyncManager sync, String key, Consumer<PwrMachine> action) {
        sync.syncValue("desk_" + key, 0, new InteractionSyncHandler().setOnMousePressed(mouse -> {
            if (!reactor.isRemote()) action.accept(reactor);
        }));
        return new ButtonWidget<>().disableHoverThemeBackground(true).syncHandler("desk_" + key, 0);
    }

    private static String percent(int thousandths) {
        return "%.1f".formatted(thousandths / 10.0);
    }
}
