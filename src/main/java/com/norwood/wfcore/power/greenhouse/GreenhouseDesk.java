package com.norwood.wfcore.power.greenhouse;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;
import brachy.modularui.widgets.slot.SlotGroup;

import net.minecraft.network.chat.Component;

import com.norwood.wfcore.power.greenhouse.client.GreenhouseDeskPainter;

import static com.norwood.wfcore.power.heat.BedDesk.*;
import static com.norwood.wfcore.power.heat.BoilerDesk.*;

/** The growing tower's own window: growth, warmth and water, the trays on their way round and what each one grows. */
public final class GreenhouseDesk {

    public static final int TRAY_X = 71, TRAY_Y = 100, TRAY_WIDE = 24, TRAY_HIGH = 22, IN_ROW = 4;

    private GreenhouseDesk() {}

    static ParentWidget<?> build(GreenhouseMachine tower, PanelSyncManager sync) {
        ParentWidget<?> live = new ParentWidget<>().size(WIDTH, HEIGHT);
        live.child(hover(PRESSURE_X - BIG, BIG_Y - BIG, 2 * BIG, 2 * BIG, () -> text("tip.pace", tower.readout(GreenhouseMachine.PACE))));
        live.child(hover(FIRE_X, FIRE_Y, FIRE_WIDTH, FIRE_HEIGHT, () -> text("tip.trays", tower.readout(GreenhouseMachine.LAMPS))));
        live.child(hover(HEAT_X - SMALL, HEAT_Y - SMALL, 2 * SMALL, 2 * SMALL,
                () -> text("tip.warmth", tower.readout(GreenhouseMachine.CELSIUS), tower.readout(GreenhouseMachine.WARMTH))));
        live.child(hover(GLASS_X, GLASS_Y, GLASS_WIDTH, GLASS_HEIGHT, () -> text("tip.water", tower.readout(GreenhouseMachine.WATER))));
        SlotGroup group = new SlotGroup("trays", IN_ROW, true);
        sync.registerSlotGroup(group);
        for (int i = 0; i < GreenhouseMachine.TRAYS; i++) {
            int tray = i;
            live.child(new ItemSlot().slot(new ModularSlot(tower.seeds.storage, i).filter(stack -> GreenhouseContent.TUNING.fuel(stack) != null).slotGroup(group))
                    .background((ctx, x, y, w, h, theme) -> GreenhouseDeskPainter.tray(ctx.getGraphics(), x, y, tower, tray))
                    .tooltipDynamic(tip -> tip.addLine(Text.of(tower.planted(tray) ? text("tip.tray", Math.round(100 * tower.grown(tray)), Math.round(100 * tower.soil(tray))) : text("tip.empty"))))
                    .tooltipAutoUpdate(true)
                    .pos(TRAY_X + i % IN_ROW * TRAY_WIDE, TRAY_Y + i / IN_ROW * TRAY_HIGH));
        }
        ButtonWidget<?> power = press(tower, sync, "power", m -> m.setWorkingEnabled(!m.isWorkingEnabled()));
        live.child(power.size(CONTROL).pos(CONTROL_X - CONTROL / 2, CONTROL_Y - CONTROL / 2)
                .background((ctx, x, y, w, h, theme) -> GreenhouseDeskPainter.power(ctx.getGraphics(), x, y, tower, power.isHovering()))
                .tooltipDynamic(tip -> tip.addLine(Text.of(text(tower.isWorkingEnabled() ? "tip.stop" : "tip.start"))))
                .tooltipAutoUpdate(true));
        return new ParentWidget<>().size(WIDTH, HEIGHT).margin(4, 2)
                .child(new ParentWidget<>().size(WIDTH, HEIGHT).background((ctx, x, y, w, h, theme) -> GreenhouseDeskPainter.paint(ctx.getGraphics(), x, y, tower)))
                .child(live.setEnabledIf(widget -> tower.isFormed()));
    }

    public static Component text(String key, Object... args) {
        return Component.translatable("wfcore.power.greenhouse." + key, args);
    }
}
