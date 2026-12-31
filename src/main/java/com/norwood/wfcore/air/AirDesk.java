package com.norwood.wfcore.air;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;
import brachy.modularui.widgets.slot.SlotGroup;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import com.norwood.wfcore.air.client.AirDeskPainter;
import com.norwood.wfcore.power.desk.MotorDesk;
import com.norwood.wfcore.power.heat.client.BedDeskPainter;

import static com.norwood.wfcore.air.AirCollectorMachine.*;
import static com.norwood.wfcore.power.heat.BedDesk.*;
import static com.norwood.wfcore.power.heat.BoilerDesk.*;

/** The air collector's own window: cold and flow, the filter drawers, the fans and the cut. */
public final class AirDesk {

    public static final int FILTERS_X = FIRE_X + 1, FILTERS_Y = FIRE_Y + 7, SLOT = 18;
    private static final int[] FAN_X = { 189, 209, 199 }, FAN_Y = { 54, 54, 74 };

    private AirDesk() {}

    static ParentWidget<?> build(AirCollectorMachine air, PanelSyncManager sync) {
        ParentWidget<?> live = new ParentWidget<>().size(WIDTH, HEIGHT);
        live.child(hover(PRESSURE_X - BIG, BIG_Y - BIG, 2 * BIG, 2 * BIG, () -> text("tip.cold", air.readout(COLD))));
        live.child(hover(HEAT_X - SMALL, HEAT_Y - SMALL, 2 * SMALL, 2 * SMALL, () -> flow(air)));
        live.child(hover(GLASS_X, GLASS_Y, GLASS_WIDTH, GLASS_HEIGHT, () -> dust(air)));
        SlotGroup filters = new SlotGroup("air_filters", DRAWERS, true);
        sync.registerSlotGroup(filters);
        for (int i = 0; i < FILTERS; i++) {
            live.child(new ItemSlot().slot(new ModularSlot(air.filters.storage, i).filter(stack -> stack.is(AirContent.FILTER.get())).slotGroup(filters))
                    .background((ctx, x, y, w, h, theme) -> BedDeskPainter.slot(ctx.getGraphics(), x, y))
                    .tooltip(tip -> tip.addLine(Text.of(text("tip.filter"))))
                    .pos(FILTERS_X + SLOT * (i % DRAWERS), FILTERS_Y + SLOT * (i / DRAWERS)));
        }
        sync.registerSlotGroup("air_fans", 1);
        for (int i = 0; i < FANS; i++) {
            Component name = air.rotorName(i);
            live.child(new ItemSlot().slot(MotorDesk.rotorSlot(air.rack(), i, "air_fans", air::rotorsFree))
                    .background((ctx, x, y, w, h, theme) -> BedDeskPainter.slot(ctx.getGraphics(), x, y))
                    .tooltip(tip -> tip.addLine(Text.of(name)).addLine(Text.of(text("tip.fan"))))
                    .pos(FAN_X[i], FAN_Y[i]));
        }
        for (int i = 1; i <= AirMix.CUTS; i++) {
            int level = i;
            ButtonWidget<?> step = press(air, sync, "cut" + i, m -> m.setCut(level));
            live.child(step.size(step(i + 1, AirMix.CUTS) - step(i, AirMix.CUTS), STEPS_HEIGHT).pos(step(i, AirMix.CUTS), STEPS_Y)
                    .background((ctx, x, y, w, h, theme) -> AirDeskPainter.cut(ctx.getGraphics(), x, y, step(level + 1, AirMix.CUTS) - step(level, AirMix.CUTS), air, level, step.isHovering()))
                    .tooltip(tip -> tip.addLine(Text.of(text("tip.cut" + level)))));
        }
        ButtonWidget<?> power = press(air, sync, "power", m -> m.setWorkingEnabled(!m.isWorkingEnabled()));
        live.child(power.size(CONTROL).pos(CONTROL_X - CONTROL / 2, CONTROL_Y - CONTROL / 2)
                .background((ctx, x, y, w, h, theme) -> AirDeskPainter.power(ctx.getGraphics(), x, y, air, power.isHovering()))
                .tooltipDynamic(tip -> tip.addLine(Text.of(text(air.isWorkingEnabled() ? "tip.stop" : "tip.start"))))
                .tooltipAutoUpdate(true));
        return new ParentWidget<>().size(WIDTH, HEIGHT).margin(4, 2)
                .child(new ParentWidget<>().size(WIDTH, HEIGHT).background((ctx, x, y, w, h, theme) -> AirDeskPainter.paint(ctx.getGraphics(), x, y, air)))
                .child(live.setEnabledIf(widget -> air.isFormed()));
    }

    private static Component flow(AirCollectorMachine air) {
        MutableComponent tip = text("tip.flow", "%.1f".formatted(air.readout(FLOW) / 10.0), air.readout(POWER));
        air.productLines().forEach(line -> tip.append("\n").append(line));
        return tip;
    }

    private static Component dust(AirCollectorMachine air) {
        MutableComponent tip = text("tip.dust", air.readout(DUST));
        if (air.readout(SMOKERS) > 0) tip.append("\n").append(text("tip.smokers", air.readout(SMOKERS)));
        String[] places = { "roofed", "cave", "swamp", "desert", "sea", "high" };
        for (int bit = 0; bit < places.length; bit++) if ((air.readout(SITE) >> bit & 1) != 0) tip.append("\n").append(text("site." + places[bit]));
        return tip;
    }

    public static MutableComponent text(String key, Object... args) {
        return Component.translatable("wfcore.air." + key, args);
    }
}
