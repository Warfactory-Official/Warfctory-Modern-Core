package com.norwood.wfcore.glyphid;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import com.norwood.wfcore.glyphid.client.FarmDeskPainter;
import com.norwood.wfcore.power.heat.client.BedDeskPainter;
import com.wf.wflib.colony.api.GlyphidEggs;

import static com.norwood.wfcore.power.heat.BedDesk.*;
import static com.norwood.wfcore.power.heat.BoilerDesk.*;

/** The glyphid farm's own window: strain, food and gas, the egg she makes and how hard she is driven. */
public final class FarmDesk {

    private FarmDesk() {}

    static ParentWidget<?> build(FarmMachine farm, PanelSyncManager sync) {
        ParentWidget<?> live = new ParentWidget<>().size(WIDTH, HEIGHT);
        live.child(hover(PRESSURE_X - BIG, BIG_Y - BIG, 2 * BIG, 2 * BIG, () -> text("tip.strain", farm.readout(FarmMachine.STRAIN))));
        live.child(hover(FIRE_X, FIRE_Y, FIRE_WIDTH, FIRE_HEIGHT, () -> farm.readout(FarmMachine.STATE) == FarmMachine.GROWING ? text("tip.growth", farm.readout(FarmMachine.GROWTH)) :
                farm.caste() == null ? text("tip.no_meal") : text("tip.egg", caste(farm.caste()), farm.readout(FarmMachine.EGG))));
        live.child(hover(HEAT_X - SMALL, HEAT_Y - SMALL, 2 * SMALL, 2 * SMALL, () -> text("tip.food", farm.readout(FarmMachine.FOOD), farm.readout(FarmMachine.HUNGER))));
        live.child(hover(GLASS_X, GLASS_Y, GLASS_WIDTH, GLASS_HEIGHT, () -> text("tip.gas", farm.readout(FarmMachine.GAS))));
        live.child(new ItemSlot().slot(new ModularSlot(farm.cradle.storage, 0).filter(GlyphidEggs::royal))
                .background((ctx, x, y, w, h, theme) -> BedDeskPainter.slot(ctx.getGraphics(), x, y))
                .tooltip(tip -> tip.addLine(Text.of(text("tip.cradle"))))
                .setEnabledIf(slot -> !farm.hasQueen())
                .pos(FIRE_X + FIRE_WIDTH / 2 - 9, STEPS_Y + 1));
        for (int i = 1; i <= FarmMachine.PACES; i++) {
            int level = i;
            ButtonWidget<?> step = press(farm, sync, "pace" + i, m -> m.setPace(level));
            live.child(step.size(step(i + 1, FarmMachine.PACES) - step(i, FarmMachine.PACES), STEPS_HEIGHT).pos(step(i, FarmMachine.PACES), STEPS_Y)
                    .background((ctx, x, y, w, h, theme) -> FarmDeskPainter.pace(ctx.getGraphics(), x, y, step(level + 1, FarmMachine.PACES) - step(level, FarmMachine.PACES), farm, level, step.isHovering()))
                    .tooltip(tip -> tip.addLine(Text.of(text("tip.pace", level))))
                    .setEnabledIf(button -> farm.hasQueen()));
        }
        ButtonWidget<?> power = press(farm, sync, "power", m -> m.setWorkingEnabled(!m.isWorkingEnabled()));
        live.child(power.size(CONTROL).pos(CONTROL_X - CONTROL / 2, CONTROL_Y - CONTROL / 2)
                .background((ctx, x, y, w, h, theme) -> FarmDeskPainter.power(ctx.getGraphics(), x, y, farm, power.isHovering()))
                .tooltipDynamic(tip -> tip.addLine(Text.of(text(farm.isWorkingEnabled() ? "tip.rest" : "tip.work"))))
                .tooltipAutoUpdate(true));
        return new ParentWidget<>().size(WIDTH, HEIGHT).margin(4, 2)
                .child(new ParentWidget<>().size(WIDTH, HEIGHT).background((ctx, x, y, w, h, theme) -> FarmDeskPainter.paint(ctx.getGraphics(), x, y, farm)))
                .child(live.setEnabledIf(widget -> farm.isFormed()));
    }

    public static Component text(String key, Object... args) {
        return Component.translatable("wfcore.glyphid.farm." + key, args);
    }

    public static Component caste(ResourceLocation caste) {
        return Component.translatableWithFallback("glyphid.caste." + caste.getNamespace() + "." + caste.getPath(), caste.getPath());
    }
}
