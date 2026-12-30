package com.norwood.wfcore.power.rtg;

import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;
import brachy.modularui.widgets.slot.SlotGroup;

import com.norwood.wfcore.power.rtg.client.RtgDeskPainter;

/** An RTG hatch's own window: pellet slots, power now, time until the next pellet is spent. */
public final class RtgDesk {

    public static final int WIDTH = 176, HEIGHT = 96, SLOTS_Y = 20, ROW = 8, LCD_Y = 62;

    private RtgDesk() {}

    static ParentWidget<?> build(RtgHatchMachine hatch, PanelSyncManager sync) {
        ParentWidget<?> desk = new ParentWidget<>().size(WIDTH, HEIGHT)
                .background((ctx, x, y, w, h, theme) -> RtgDeskPainter.paint(ctx.getGraphics(), x, y, hatch));
        int slots = hatch.slots(), across = Math.min(ROW, slots), rows = (slots + ROW - 1) / ROW;
        SlotGroup group = new SlotGroup("rtg_pellets", across, true);
        sync.registerSlotGroup(group);
        for (int i = 0; i < slots; i++) {
            desk.child(new ItemSlot().slot(new ModularSlot(hatch.pellets.storage, i)
                    .filter(stack -> stack.getItem() instanceof RtgPelletItem).slotGroup(group))
                    .background((ctx, x, y, w, h, theme) -> RtgDeskPainter.slot(ctx.getGraphics(), x, y))
                    .pos((WIDTH - 18 * across) / 2 + 18 * (i % ROW), SLOTS_Y + (2 - rows) * 9 + 18 * (i / ROW)));
        }
        return desk;
    }
}
