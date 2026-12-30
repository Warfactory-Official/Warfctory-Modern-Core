package com.norwood.wfcore.power.heat;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;

import net.minecraft.network.chat.Component;

import com.norwood.wfcore.power.heat.client.StirlingDeskPainter;

import static com.norwood.wfcore.power.heat.BoilerDesk.*;

/** The Stirling engine's own window: hot end, pressure, power, how well the bed keeps up, and a handwheel for the pressure. */
public final class StirlingDesk {

    public static final int WHEEL_X = 125, WHEEL_Y = 121;

    private StirlingDesk() {}

    static ParentWidget<?> build(StirlingMachine engine, PanelSyncManager sync) {
        ParentWidget<?> desk = new ParentWidget<>().size(WIDTH, HEIGHT)
                .background((ctx, x, y, w, h, theme) -> StirlingDeskPainter.paint(ctx.getGraphics(), x, y, engine));
        ParentWidget<?> live = new ParentWidget<>().size(WIDTH, HEIGHT);
        live.child(hover(PRESSURE_X - BIG, BIG_Y - BIG, 2 * BIG, 2 * BIG, () -> heat(engine)));
        live.child(hover(STEAM_X - BIG, BIG_Y - BIG, 2 * BIG, 2 * BIG,
                () -> label("stirling.tip.pressure", tenths(engine.readout(StirlingMachine.BAR)), engine.pressure(), StirlingMachine.MOST_BAR)));
        live.child(hover(HEAT_X - SMALL, HEAT_Y - SMALL, 2 * SMALL, 2 * SMALL,
                () -> label("stirling.tip.power", tenths(engine.readout(StirlingMachine.OUTPUT)), engine.readout(StirlingMachine.EFFICIENCY) / 10)));
        live.child(hover(GLASS_X, GLASS_Y, GLASS_WIDTH, GLASS_HEIGHT, () -> label("stirling.tip.share", engine.readout(StirlingMachine.SHARE) / 10)));
        live.child(power(engine, sync));

        for (int by : new int[] { -1, 1 }) {
            ButtonWidget<?> half = press(engine, sync, by < 0 ? "less" : "more", m -> m.setPressure(m.pressure() + by));
            live.child(half.size(CONTROL / 2 + 8, CONTROL).pos(by < 0 ? WHEEL_X - CONTROL / 2 - 8 : WHEEL_X, WHEEL_Y - CONTROL / 2)
                    .background((ctx, x, y, w, h, theme) -> StirlingDeskPainter.half(ctx.getGraphics(), x, y, engine, by, half.isHovering()))
                    .tooltip(tip -> tip.addLine(Text.of(label(by < 0 ? "stirling.tip.less" : "stirling.tip.more")))));
        }
        return desk.child(live.setEnabledIf(widget -> engine.isFormed()));
    }

    private static Component heat(StirlingMachine engine) {
        StirlingContent.Metal metal = engine.metal();
        return metal == null ? label("stirling.tip.empty") :
                label("stirling.tip.heat", engine.readout(StirlingMachine.CELSIUS), metal.material().getLocalizedName(), engine.readout(StirlingMachine.LIMIT), engine.worn());
    }

    public static String tenths(int value) {
        return value / 10 + "." + value % 10;
    }
}
