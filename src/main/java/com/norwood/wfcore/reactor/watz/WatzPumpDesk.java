package com.norwood.wfcore.reactor.watz;

import com.norwood.wfcore.reactor.client.DeskPaint;
import com.norwood.wfcore.reactor.watz.client.WatzPumpDeskPainter;

import net.minecraft.network.chat.Component;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.value.sync.InteractionSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;

import java.util.function.Supplier;

/** The pump's own window: impeller and speed left, steam and heat of the stack below right, what stops it at the bottom. */
public final class WatzPumpDesk {

    public static final int WIDTH = 248, HEIGHT = 171;
    public static final int LEFT = 8, LEFT_WIDTH = 100, WHEEL_X = 58, WHEEL_Y = 52, SPEED_Y = 98, BUTTON_Y = 121, STACK_Y = 138;
    public static final int STEAM_X = 146, HEAT_X = 206, DIAL_Y = 36, LAMP_X = 118, LAMP_Y = 82, LAMP_WIDTH = 58, LAMP_STEP_X = 62, LAMP_STEP_Y = 19, MESSAGE_Y = 153;
    private static final String KEY = "wfcore.reactor.watz_pump.desk.";

    private WatzPumpDesk() {}

    static ParentWidget<?> build(WatzPumpMachine pump, PanelSyncManager sync) {
        ParentWidget<?> live = new ParentWidget<>().size(WIDTH, HEIGHT);
        live.child(tip(LEFT, 8, LEFT_WIDTH, 110, () -> Component.translatable(KEY + "tip.speed", percent(pump.getSetting()), percent(pump.isTurning() ? pump.getSetting() : 0))));
        live.child(tip(STEAM_X - 26, DIAL_Y - 26, 52, 68, () -> Component.translatable(KEY + "tip.steam", pump.readout(WatzPumpMachine.STEAM))));
        live.child(tip(HEAT_X - 26, DIAL_Y - 26, 52, 68, () -> Component.translatable(KEY + "tip.heat", pump.readout(WatzPumpMachine.HEAT) / 10,
                pump.readout(WatzPumpMachine.WARN) / 10, pump.readout(WatzPumpMachine.DANGER) / 10)));
        live.child(button(pump, sync, "slower", -1).pos(LEFT + 3, BUTTON_Y));
        live.child(button(pump, sync, "faster", 1).pos(LEFT + 51, BUTTON_Y));
        return new ParentWidget<>().size(WIDTH, HEIGHT)
                .background((ctx, x, y, w, h, theme) -> WatzPumpDeskPainter.paint(ctx.getGraphics(), x, y, pump))
                .child(live.setEnabledIf(widget -> pump.isFormed()));
    }

    private static int percent(int setting) {
        return 100 * setting / WatzMachine.PUMP_STEPS;
    }

    private static ParentWidget<?> tip(int x, int y, int width, int height, Supplier<Component> tip) {
        return new ParentWidget<>().size(width, height).pos(x, y).tooltipDynamic(lines -> {
            for (String line : tip.get().getString().split("\n")) lines.addLine(Text.of(Component.literal(line)));
        }).tooltipAutoUpdate(true);
    }

    private static ButtonWidget<?> button(WatzPumpMachine pump, PanelSyncManager sync, String key, int step) {
        sync.syncValue("desk_" + key, 0, new InteractionSyncHandler().setOnMousePressed(mouse -> {
            if (!pump.isRemote()) pump.setSetting(pump.getSetting() + step);
        }));
        ButtonWidget<?> button = new ButtonWidget<>();
        return button.disableHoverThemeBackground(true).syncHandler("desk_" + key, 0).size(46, 14)
                .background((ctx, x, y, w, h, theme) -> DeskPaint.button(ctx.getGraphics(), x, y, w, h,
                        Component.translatable("wfcore.reactor.watz.desk." + key), 0, button.isHovering()));
    }
}
