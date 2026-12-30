package com.norwood.wfcore.power.heat;

import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import com.norwood.wfcore.power.heat.client.AlloyerDeskPainter;

import static com.norwood.wfcore.power.heat.BedDesk.*;
import static com.norwood.wfcore.power.heat.BoilerDesk.*;

/** The primitive alloyer's own window: speed, a cut through the pot, heat waiting in the bed, metal waiting in the hatch. */
final class AlloyerDesk {

    private AlloyerDesk() {}

    static ParentWidget<?> build(PrimitiveAlloyerMachine alloyer, PanelSyncManager sync) {
        ParentWidget<?> desk = new ParentWidget<>().size(WIDTH, HEIGHT)
                .background((ctx, x, y, w, h, theme) -> AlloyerDeskPainter.paint(ctx.getGraphics(), x, y, alloyer));
        ParentWidget<?> live = new ParentWidget<>().size(WIDTH, HEIGHT);
        live.child(hover(PRESSURE_X - BIG, BIG_Y - BIG, 2 * BIG, 2 * BIG,
                () -> alloyer.readout(PrimitiveAlloyerMachine.TO) == 0 ? label("heat.tip.dial", alloyer.readout(PrimitiveAlloyerMachine.CELSIUS)) :
                        label("heat.tip.range", alloyer.readout(PrimitiveAlloyerMachine.CELSIUS), alloyer.readout(PrimitiveAlloyerMachine.FROM), alloyer.readout(PrimitiveAlloyerMachine.TO))));
        live.child(hover(FIRE_X, FIRE_Y, FIRE_WIDTH, FIRE_HEIGHT, () -> label("alloyer.tip.melt", alloyer.readout(PrimitiveAlloyerMachine.PROGRESS) / 10)));
        live.child(hover(HEAT_X - SMALL, HEAT_Y - SMALL, 2 * SMALL, 2 * SMALL, () -> label("alloyer.tip.speed", alloyer.speedPercent(), alloyer.readout(PrimitiveAlloyerMachine.HEAT))));
        live.child(hover(GLASS_X, GLASS_Y, GLASS_WIDTH, GLASS_HEIGHT, () -> label("alloyer.tip.out", alloyer.readout(PrimitiveAlloyerMachine.OUTLET) / 10)));
        live.child(slagSlot(alloyer.slag));
        live.child(power(alloyer, sync));
        return desk.child(live.setEnabledIf(widget -> alloyer.isFormed()));
    }
}
