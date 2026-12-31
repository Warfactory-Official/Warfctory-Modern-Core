package com.norwood.wfcore.glyphid;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;

import net.minecraft.network.chat.Component;

import com.norwood.wfcore.glyphid.client.IncubatorDeskPainter;
import com.norwood.wfcore.power.heat.client.BedDeskPainter;

import static com.norwood.wfcore.power.heat.BedDesk.*;
import static com.norwood.wfcore.power.heat.BoilerDesk.*;

/** The incubator's own window: how fast it hatches, the pods and how many of them to keep full. */
public final class IncubatorDesk {

    private IncubatorDesk() {}

    static ParentWidget<?> build(IncubatorMachine row, PanelSyncManager sync) {
        ParentWidget<?> live = new ParentWidget<>().size(WIDTH, HEIGHT);
        live.child(hover(PRESSURE_X - BIG, BIG_Y - BIG, 2 * BIG, 2 * BIG, () -> text("tip.pace", row.readout(IncubatorMachine.PACE))));
        live.child(hover(FIRE_X, FIRE_Y, FIRE_WIDTH, FIRE_HEIGHT, () -> text("tip.pods", row.readout(IncubatorMachine.BUSY), row.pods())));
        live.child(hover(HEAT_X - SMALL, HEAT_Y - SMALL, 2 * SMALL, 2 * SMALL, () -> text("tip.fill")));
        live.child(hover(GLASS_X, GLASS_Y, GLASS_WIDTH, GLASS_HEIGHT, () -> text("tip.next", row.readout(IncubatorMachine.NEXT))));
        live.child(turn(row, sync, "less", -1).pos(FIRE_X, TURN_Y));
        live.child(turn(row, sync, "more", 1).pos(FIRE_X + FIRE_WIDTH - TURN_WIDTH, TURN_Y));
        ButtonWidget<?> power = press(row, sync, "power", m -> m.setWorkingEnabled(!m.isWorkingEnabled()));
        live.child(power.size(CONTROL).pos(CONTROL_X - CONTROL / 2, CONTROL_Y - CONTROL / 2)
                .background((ctx, x, y, w, h, theme) -> IncubatorDeskPainter.power(ctx.getGraphics(), x, y, row, power.isHovering()))
                .tooltipDynamic(tip -> tip.addLine(Text.of(text(row.isWorkingEnabled() ? "tip.stop" : "tip.start"))))
                .tooltipAutoUpdate(true));
        return new ParentWidget<>().size(WIDTH, HEIGHT).margin(4, 2)
                .child(new ParentWidget<>().size(WIDTH, HEIGHT).background((ctx, x, y, w, h, theme) -> IncubatorDeskPainter.paint(ctx.getGraphics(), x, y, row)))
                .child(live.setEnabledIf(widget -> row.isFormed()));
    }

    private static ButtonWidget<?> turn(IncubatorMachine row, PanelSyncManager sync, String key, int by) {
        ButtonWidget<?> button = press(row, sync, key, m -> m.setWanted(m.wanted() + by));
        return button.size(TURN_WIDTH, TURN_HEIGHT)
                .background((ctx, x, y, w, h, theme) -> BedDeskPainter.turn(ctx.getGraphics(), x, y, by > 0, button.isHovering()))
                .tooltip(tip -> tip.addLine(Text.of(text(by > 0 ? "tip.more" : "tip.less"))));
    }

    public static Component text(String key, Object... args) {
        return Component.translatable("wfcore.glyphid.incubator." + key, args);
    }
}
