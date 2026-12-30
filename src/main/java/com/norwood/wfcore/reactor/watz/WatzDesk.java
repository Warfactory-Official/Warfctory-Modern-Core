package com.norwood.wfcore.reactor.watz;

import com.norwood.wfcore.reactor.client.DeskPaint;
import com.norwood.wfcore.reactor.watz.client.WatzDeskPainter;

import net.minecraft.network.chat.Component;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.value.sync.InteractionSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;
import brachy.modularui.widgets.slot.SlotGroup;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** A segment's own window: the stack as a column, this segment's pellet lattice, gauges, lamps, pump and SCRAM. */
public final class WatzDesk {

    public static final int WIDTH = 316, HEIGHT = 212;
    public static final int STACK_X = 6, STACK_WIDTH = 86, DRUM_X = 18, DRUM_WIDTH = 70, DRUM = 15, PUMP_HEIGHT = 22, DRUMS_BOTTOM = 164,
            SUMP_Y = 168, SUMP_HEIGHT = 21;
    public static final int HEAT_X = 136, HEAT_Y = 34, FLUX_X = 116, STEAM_X = 156, SMALL_Y = 98, LAMP_X = 96, LAMP_Y = 137, LAMP_WIDTH = 39,
            LAMP_STEP_X = 41, LAMP_STEP_Y = 13;
    public static final int LATTICE_X = 188, LATTICE_Y = 15, PITCH = 19, PUMP_X = 180, PUMP_Y = 140, SCRAM_X = 267, SCRAM_Y = 145, SCRAM = 40,
            MESSAGE_Y = 196;
    /** Pellet slots per row of the octagonal lattice. */
    private static final int[] ROWS = { 2, 4, 6, 6, 4, 2 };
    private static final String KEY = "wfcore.reactor.watz.desk.";

    private WatzDesk() {}

    static ParentWidget<?> build(WatzMachine watz, PanelSyncManager sync) {
        ParentWidget<?> desk = new ParentWidget<>().size(WIDTH, HEIGHT)
                .background((ctx, x, y, w, h, theme) -> WatzDeskPainter.paint(ctx.getGraphics(), x, y, watz));
        ParentWidget<?> live = new ParentWidget<>().size(WIDTH, HEIGHT);
        controls(live, watz, sync);
        desk.child(live.setEnabledIf(widget -> watz.isFormed()));

        SlotGroup group = new SlotGroup("watz_pellets", 6, true);
        sync.registerSlotGroup(group);
        int slot = 0;
        for (int row = 0; row < ROWS.length; row++) {
            for (int column = (6 - ROWS[row]) / 2; column < (6 + ROWS[row]) / 2; column++) {
                desk.child(new ItemSlot().slot(new ModularSlot(watz.pellets.storage, slot++).slotGroup(group))
                        .background((ctx, x, y, w, h, theme) -> WatzDeskPainter.socket(ctx.getGraphics(), x, y))
                        .pos(LATTICE_X + PITCH * column, LATTICE_Y + PITCH * row));
            }
        }
        return desk;
    }

    private static void controls(ParentWidget<?> desk, WatzMachine watz, PanelSyncManager sync) {
        desk.child(hover(STACK_X + 3, DRUMS_BOTTOM - 8 * DRUM - PUMP_HEIGHT, STACK_WIDTH - 6, 8 * DRUM + PUMP_HEIGHT)
                .tooltipDynamic(tip -> {
                    int[] heats = watz.heats();
                    tip.addLine(Text.lang(KEY + "tip.stack"));
                    for (int i = heats.length - 1; i >= 0; i--) {
                        tip.addLine(Text.of(Component.translatable(KEY + (i + 1 == watz.readout(WatzMachine.PLACE) ? "tip.here" : "tip.segment"),
                                i + 1, percent(heats[i]))));
                    }
                }).tooltipAutoUpdate(true));
        desk.child(hover(DRUM_X, SUMP_Y, DRUM_WIDTH, SUMP_HEIGHT)
                .tooltipDynamic(tip -> tip.addLine(Text.of(Component.translatable(KEY + "tip.mud", percent(watz.readout(WatzMachine.MUD)),
                        percent(watz.readout(WatzMachine.MUD_LIMIT))))))
                .tooltipAutoUpdate(true));
        desk.child(hover(HEAT_X - 26, HEAT_Y - 26, 52, 68).tooltipDynamic(tip -> {
            tip.addLine(Text.of(Component.translatable(KEY + "tip.heat", percent(watz.readout(WatzMachine.HEAT)))));
            tip.addLine(Text.of(Component.translatable(KEY + "tip.zones", percent(watz.readout(WatzMachine.WARN)),
                    percent(watz.readout(WatzMachine.DANGER)))));
        }).tooltipAutoUpdate(true));
        desk.child(dial(FLUX_X, () -> Component.translatable(KEY + "tip.flux", watz.readout(WatzMachine.FLUX))));
        desk.child(dial(STEAM_X, () -> Component.translatable(KEY + "tip.steam", watz.readout(WatzMachine.STEAM))));
        desk.child(hover(LAMP_X, LAMP_Y, LAMP_STEP_X + LAMP_WIDTH, 4 * LAMP_STEP_Y)
                .tooltipDynamic(tip -> tip.addLine(Text.of(WatzDeskPainter.message(watz))))
                .tooltipAutoUpdate(true));
        desk.child(hover(PUMP_X, PUMP_Y, 82, 32).tooltipDynamic(tip -> {
            int setting = watz.readout(WatzMachine.SETTING);
            if (setting < 0) {
                tip.addLine(Text.lang(KEY + "tip.no_pump"));
                return;
            }
            tip.addLine(Text.of(Component.translatable(KEY + "tip.pump_set", 100 * setting / WatzMachine.PUMP_STEPS)));
            tip.addLine(Text.of(Component.translatable(KEY + "tip.pump_now", 100 * watz.readout(WatzMachine.PUMP) / WatzMachine.PUMP_STEPS)));
        }).tooltipAutoUpdate(true));

        desk.child(button(watz, sync, "slower", w -> w.turnPump(-1)).pos(PUMP_X + 3, PUMP_Y + 33));
        desk.child(button(watz, sync, "faster", w -> w.turnPump(1)).pos(PUMP_X + 42, PUMP_Y + 33));

        ButtonWidget<?> scram = press(watz, sync, "scram", WatzMachine::hitScram);
        desk.child(scram.size(SCRAM).pos(SCRAM_X, SCRAM_Y)
                .background((ctx, x, y, w, h, theme) -> WatzDeskPainter.scram(ctx.getGraphics(), x, y, watz.isWorkingEnabled(), scram.isHovering()))
                .tooltipDynamic(tip -> tip.addLine(Text.lang(KEY + (watz.isWorkingEnabled() ? "tip.scram" : "tip.start"))))
                .tooltipAutoUpdate(true));
    }

    private static ParentWidget<?> hover(int x, int y, int width, int height) {
        return new ParentWidget<>().size(width, height).pos(x, y);
    }

    private static ParentWidget<?> dial(int x, Supplier<Component> tip) {
        return hover(x - 19, SMALL_Y - 18, 38, 51).tooltipDynamic(lines -> lines.addLine(Text.of(tip.get()))).tooltipAutoUpdate(true);
    }

    private static ButtonWidget<?> button(WatzMachine watz, PanelSyncManager sync, String key, Consumer<WatzMachine> action) {
        ButtonWidget<?> button = press(watz, sync, key, action);
        return button.size(37, 14).background((ctx, x, y, w, h, theme) -> DeskPaint.button(ctx.getGraphics(), x, y, w, h,
                Component.translatable(KEY + key), 0, button.isHovering()));
    }

    private static ButtonWidget<?> press(WatzMachine watz, PanelSyncManager sync, String key, Consumer<WatzMachine> action) {
        sync.syncValue("desk_" + key, 0, new InteractionSyncHandler().setOnMousePressed(mouse -> {
            if (!watz.isRemote()) action.accept(watz);
        }));
        return new ButtonWidget<>().disableHoverThemeBackground(true).syncHandler("desk_" + key, 0);
    }

    private static String percent(int thousandths) {
        return "%.1f".formatted(thousandths / 10.0);
    }
}
