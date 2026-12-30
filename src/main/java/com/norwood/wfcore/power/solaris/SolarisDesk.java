package com.norwood.wfcore.power.solaris;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;

import net.minecraft.network.chat.Component;

import com.norwood.wfcore.power.solaris.client.SolarisDeskPainter;

import static com.norwood.wfcore.power.heat.BedDesk.*;
import static com.norwood.wfcore.power.heat.BoilerDesk.*;

/** The Solaris Furnace's own window: light on the coils, recipes at once, tower and mirrors. */
public final class SolarisDesk {

    private SolarisDesk() {}

    static ParentWidget<?> build(SolarisMachine furnace, PanelSyncManager sync) {
        ParentWidget<?> live = new ParentWidget<>().size(WIDTH, HEIGHT);
        live.child(hover(PRESSURE_X - BIG, BIG_Y - BIG, 2 * BIG, 2 * BIG,
                () -> text("tip.light", tenths(furnace.readout(SolarisMachine.SUNS)), tenths(furnace.readout(SolarisMachine.LIMIT)))));
        live.child(hover(FIRE_X, FIRE_Y, FIRE_WIDTH, FIRE_HEIGHT,
                () -> text("tip.mirrors", furnace.readout(SolarisMachine.LINKED), furnace.readout(SolarisMachine.LIT), furnace.readout(SolarisMachine.STRENGTH))));
        live.child(hover(HEAT_X - SMALL, HEAT_Y - SMALL, 2 * SMALL, 2 * SMALL, () -> text("tip.runs", tenths(furnace.readout(SolarisMachine.RUNS)))));
        live.child(hover(GLASS_X, GLASS_Y, GLASS_WIDTH, GLASS_HEIGHT, () -> text("tip.done", furnace.readout(SolarisMachine.PROGRESS) / 10)));
        ButtonWidget<?> power = press(furnace, sync, "power", m -> m.setWorkingEnabled(!m.isWorkingEnabled()));
        live.child(power.size(CONTROL).pos(CONTROL_X - CONTROL / 2, CONTROL_Y - CONTROL / 2)
                .background((ctx, x, y, w, h, theme) -> SolarisDeskPainter.power(ctx.getGraphics(), x, y, furnace, power.isHovering()))
                .tooltipDynamic(tip -> tip.addLine(Text.of(label(furnace.isWorkingEnabled() ? "tip.stop" : "tip.start"))))
                .tooltipAutoUpdate(true));
        return new ParentWidget<>().size(WIDTH, HEIGHT).margin(4, 2)
                .child(new ParentWidget<>().size(WIDTH, HEIGHT).background((ctx, x, y, w, h, theme) -> SolarisDeskPainter.paint(ctx.getGraphics(), x, y, furnace)))
                .child(live.setEnabledIf(widget -> furnace.isFormed()));
    }

    public static Component text(String key, Object... args) {
        return Component.translatable("wfcore.power.solaris." + key, args);
    }

    public static String tenths(int value) {
        return value % 10 == 0 ? Integer.toString(value / 10) : value / 10 + "." + value % 10;
    }
}
