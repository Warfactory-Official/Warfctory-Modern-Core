package com.norwood.wfcore.reactor.research;

import com.norwood.wfcore.reactor.client.DeskPaint;
import com.norwood.wfcore.reactor.research.client.ResearchReactorDeskPainter;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.value.sync.InteractionSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** The research reactor's window: plates, capsules, gauges, lamps, rod drive and SCRAM. */
public final class ResearchReactorDesk {

    public static final int WIDTH = 316, HEIGHT = 212;
    public static final int MAP_X = 9, MAP_Y = 22, TILE = 32, CAPSULE_TITLE_Y = 125, CAPSULE_Y = 140, CAPSULE_HEIGHT = 46, LEFT_WIDTH = 129;
    public static final int HEAT_X = 172, WATER_X = 230, BIG_Y = 34, FLUX_X = 201, SMALL_Y = 92, LAMP_X = 145, LAMP_Y = 136, LAMP_WIDTH = 55, LAMP_STEP_X = 57, LAMP_STEP_Y = 19;
    public static final int ROD_X = 263, ROD_Y = 21, ROD_HEIGHT = 82, SCRAM_X = 266, SCRAM_Y = 143, SCRAM = 40, MESSAGE_Y = 195;
    private static final int[] STEPS = { 10, 1, -1, -10 };
    private static final String KEY = "wfcore.reactor.research.desk.";

    private ResearchReactorDesk() {}

    /** Left edge of a plate: the core is seen from above, the front below. */
    public static int left(int plate) {
        return MAP_X + (ResearchReactorSim.COLUMNS - 1 - plate % ResearchReactorSim.COLUMNS) * TILE;
    }

    public static int top(int plate) {
        return MAP_Y + (ResearchReactorSim.ROWS - 1 - plate / ResearchReactorSim.COLUMNS) * TILE;
    }

    static ParentWidget<?> build(ResearchReactorMachine reactor, PanelSyncManager sync) {
        ParentWidget<?> desk = new ParentWidget<>().size(WIDTH, HEIGHT)
                .background((ctx, x, y, w, h, theme) -> ResearchReactorDeskPainter.paint(ctx.getGraphics(), x, y, reactor));
        for (int i = 0; i < ResearchReactorSim.PLATES; i++) {
            int plate = i;
            desk.child(gauge(left(i), top(i), TILE, TILE, () -> reactor.slotItem(plate) == 0 ? Component.translatable(KEY + "tip.no_plate") :
                    Component.translatable(KEY + "tip.plate", name(reactor, plate), reactor.slotWear(plate))));
        }
        for (int i = 0; i < ResearchReactorMachine.CAPSULES; i++) {
            int capsule = i;
            desk.child(gauge(MAP_X + TILE * i, CAPSULE_Y, TILE, CAPSULE_HEIGHT, () -> capsuleTip(reactor, capsule)));
        }
        desk.child(gauge(HEAT_X - 26, BIG_Y - 26, 52, 68, () -> Component.translatable(KEY + "tip.heat", reactor.readout(ResearchReactorMachine.HEAT),
                reactor.readout(ResearchReactorMachine.MELTS_AT))));
        desk.child(gauge(WATER_X - 26, BIG_Y - 26, 52, 68, () -> Component.translatable(KEY + "tip.water", reactor.readout(ResearchReactorMachine.WATER),
                ResearchReactorMachine.MOST_WATER)));
        desk.child(gauge(FLUX_X - 19, SMALL_Y - 18, 38, 51, () -> Component.translatable(KEY + "tip.flux", reactor.readout(ResearchReactorMachine.FLUX))));
        desk.child(gauge(ROD_X, ROD_Y, 16, ROD_HEIGHT, () -> Component.translatable(KEY + "tip.rods", reactor.readout(ResearchReactorMachine.ROD),
                reactor.readout(ResearchReactorMachine.TARGET))));
        desk.child(gauge(LAMP_X, LAMP_Y, LAMP_STEP_X + LAMP_WIDTH, 3 * LAMP_STEP_Y, () -> ResearchReactorDeskPainter.message(reactor)));
        for (int i = 0; i < STEPS.length; i++) {
            int step = STEPS[i];
            ButtonWidget<?> button = press(reactor, sync, "rods" + i, machine -> machine.moveRods(step));
            Component text = Component.literal((step > 0 ? "+" : "") + step);
            desk.child(button.size(27, 17).pos(ROD_X + 19, ROD_Y + 21 * i)
                    .background((ctx, x, y, w, h, theme) -> DeskPaint.button(ctx.getGraphics(), x, y, w, h, text, 0, button.isHovering()))
                    .tooltipDynamic(tip -> tip.addLine(Text.of(Component.translatable(KEY + (step > 0 ? "tip.out" : "tip.in"), Math.abs(step))))));
        }
        ButtonWidget<?> scram = press(reactor, sync, "scram", ResearchReactorMachine::hitScram);
        return desk.child(scram.size(SCRAM).pos(SCRAM_X, SCRAM_Y)
                .background((ctx, x, y, w, h, theme) -> ResearchReactorDeskPainter.scram(ctx.getGraphics(), x, y, reactor.isWorkingEnabled(), scram.isHovering()))
                .tooltipDynamic(tip -> tip.addLine(Text.lang(KEY + (reactor.isWorkingEnabled() ? "tip.scram" : "tip.start"))))
                .tooltipAutoUpdate(true));
    }

    private static Component name(ResearchReactorMachine reactor, int slot) {
        return BuiltInRegistries.ITEM.byId(reactor.slotItem(slot)).getDescription();
    }

    public static String time(int seconds) {
        return "%d:%02d".formatted(seconds / 60, seconds % 60);
    }

    private static Component capsuleTip(ResearchReactorMachine reactor, int capsule) {
        int slot = ResearchReactorSim.PLATES + capsule, dose = reactor.slotWear(slot), left = reactor.secondsLeft(capsule);
        if (reactor.slotItem(slot) == 0) return Component.translatable(KEY + "tip.no_capsule");
        if (dose >= 100) return Component.translatable(KEY + "tip.done", name(reactor, slot), dose);
        return left < 0 ? Component.translatable(KEY + "tip.waiting", name(reactor, slot), dose) : Component.translatable(KEY + "tip.capsule", name(reactor, slot), dose, time(left));
    }

    private static ParentWidget<?> gauge(int x, int y, int width, int height, Supplier<Component> tip) {
        return new ParentWidget<>().size(width, height).pos(x, y).tooltipDynamic(lines -> {
            for (String line : tip.get().getString().split("\n")) lines.addLine(Text.of(Component.literal(line)));
        }).tooltipAutoUpdate(true);
    }

    private static ButtonWidget<?> press(ResearchReactorMachine reactor, PanelSyncManager sync, String key, Consumer<ResearchReactorMachine> action) {
        sync.syncValue("desk_" + key, 0, new InteractionSyncHandler().setOnMousePressed(mouse -> {
            if (!reactor.isRemote()) action.accept(reactor);
        }));
        return new ButtonWidget<>().disableHoverThemeBackground(true).syncHandler("desk_" + key, 0);
    }
}
