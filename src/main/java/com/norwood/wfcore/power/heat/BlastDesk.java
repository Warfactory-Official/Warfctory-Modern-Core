package com.norwood.wfcore.power.heat;

import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;
import brachy.modularui.widgets.slot.SlotGroup;

import com.norwood.wfcore.power.heat.client.BedDeskPainter;
import com.norwood.wfcore.power.heat.client.BlastDeskPainter;

import static com.norwood.wfcore.power.heat.BedDesk.*;
import static com.norwood.wfcore.power.heat.BoilerDesk.*;

/** The blast furnace's own window: speed, its stacks, iron and fuel in, steel and ash out. */
final class BlastDesk {

    private static final int SLOT = 18;

    private BlastDesk() {}

    static ParentWidget<?> build(LargeBlastFurnaceMachine furnace, PanelSyncManager sync) {
        ParentWidget<?> desk = new ParentWidget<>().size(WIDTH, HEIGHT)
                .background((ctx, x, y, w, h, theme) -> BlastDeskPainter.paint(ctx.getGraphics(), x, y, furnace));
        ParentWidget<?> live = new ParentWidget<>().size(WIDTH, HEIGHT);
        live.child(hover(PRESSURE_X - BIG, BIG_Y - BIG, 2 * BIG, 2 * BIG, () -> furnace.readout(LargeBlastFurnaceMachine.TO) == 0 ? label("heat.tip.dial", furnace.readout(LargeBlastFurnaceMachine.CELSIUS + 1)) :
                label("heat.tip.range", furnace.readout(LargeBlastFurnaceMachine.CELSIUS + 1), furnace.readout(LargeBlastFurnaceMachine.FROM), furnace.readout(LargeBlastFurnaceMachine.TO))));
        for (int i = 0; i < BlastFurnaceShape.STACKS; i++) {
            int stack = i;
            live.child(hover(FIRE_X + 2 + 24 * i, FIRE_Y, 23, FIRE_HEIGHT, () -> label("blast.hearth." + furnace.readout(LargeBlastFurnaceMachine.HEARTH + stack), furnace.readout(LargeBlastFurnaceMachine.CELSIUS + stack))));
        }
        live.child(hover(HEAT_X - SMALL, HEAT_Y - SMALL, 2 * SMALL, 2 * SMALL, () -> label("blast.tip.speed", furnace.readout(LargeBlastFurnaceMachine.SPEED) / 100.0)));
        live.child(hover(GLASS_X, GLASS_Y, GLASS_WIDTH, GLASS_HEIGHT, () -> label("blast.tip.out", furnace.readout(LargeBlastFurnaceMachine.OUTLET) / 10)));
        live.child(hover(FIRE_X, TURN_Y, FIRE_WIDTH, TURN_HEIGHT, () -> label("blast.tip.done", furnace.readout(LargeBlastFurnaceMachine.PROGRESS) / 10)));
        SlotGroup charge = new SlotGroup("blast_charge", LargeBlastFurnaceMachine.SLOTS, true);
        sync.registerSlotGroup(charge);
        for (int i = 0; i < LargeBlastFurnaceMachine.SLOTS; i++) {
            live.child(slot(new ModularSlot(furnace.charge.storage, i).slotGroup(charge), i));
            live.child(slot(new ModularSlot(furnace.made.storage, i).accessibility(false, true), LargeBlastFurnaceMachine.SLOTS + i));
        }
        live.child(slagSlot(furnace.slag));
        live.child(power(furnace, sync));
        return desk.child(live.setEnabledIf(widget -> furnace.isFormed()));
    }

    private static ItemSlot slot(ModularSlot slot, int place) {
        return new ItemSlot().slot(slot).background((ctx, x, y, w, h, theme) -> BedDeskPainter.slot(ctx.getGraphics(), x, y))
                .pos(FIRE_X + SLOT * place + (place < LargeBlastFurnaceMachine.SLOTS ? 0 : 2), FUEL_Y);
    }
}
