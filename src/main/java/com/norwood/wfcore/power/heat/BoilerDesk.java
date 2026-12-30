package com.norwood.wfcore.power.heat;

import brachy.modularui.widgets.slot.ModularSlot;
import brachy.modularui.widgets.slot.ItemSlot;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.value.sync.InteractionSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;

import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;

import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.power.heat.client.AlloyerDeskPainter;
import com.norwood.wfcore.power.heat.client.BlastDeskPainter;
import com.norwood.wfcore.power.heat.client.BedDeskPainter;
import com.norwood.wfcore.power.heat.client.BoilerDeskPainter;
import com.norwood.wfcore.power.heat.client.StirlingDeskPainter;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** A boiler's own window: gauges, sight glass and controls in the metal it is made of. */
public final class BoilerDesk {

    public static final int WIDTH = 240, HEIGHT = 164;
    public static final int PRESSURE_X = 47, STEAM_X = 125, BIG_Y = 43, BIG = 34, HEAT_X = 209, HEAT_Y = 30, SMALL = 19, GLASS_X = 168, GLASS_Y = 14,
            GLASS_WIDTH = 16, GLASS_HEIGHT = 78, PLATE_Y = 80;
    public static final int CONTROL_X = 40, CONTROL_Y = 121, CONTROL = 40, KNOB_X = 125, KNOB_Y = 127, LAMP_X = 172, LAMP_Y = 102, LAMP_WIDTH = 58,
            LAMP_STEP = 14, MESSAGE_Y = 146;
    /** Slag slot under the small gauge. */
    public static final int SLAG_X = 200, SLAG_Y = 72;
    /** Degrees Celsius at the end of a temperature dial. */
    public static final float DIAL = 1800;
    private static final String KEY = "wfcore.power.heat.desk.";

    private BoilerDesk() {}

    static ParentWidget<?> build(BoilerMachine boiler, PanelSyncManager sync) {
        ParentWidget<?> desk = new ParentWidget<>().size(WIDTH, HEIGHT)
                .background((ctx, x, y, w, h, theme) -> BoilerDeskPainter.paint(ctx.getGraphics(), x, y, boiler));
        ParentWidget<?> live = new ParentWidget<>().size(WIDTH, HEIGHT);
        live.child(hover(PRESSURE_X - BIG, BIG_Y - BIG, 2 * BIG, 2 * BIG, () -> label("tip.pressure", boiler.getPressurePercent())));
        live.child(hover(STEAM_X - BIG, BIG_Y - BIG, 2 * BIG, 2 * BIG, () -> label("tip.steam", boiler.getSteamRate(), boiler.fullSteamRate()).copy().append(boiler.heightLine())));
        live.child(hover(HEAT_X - SMALL, HEAT_Y - SMALL, 2 * SMALL, 2 * SMALL, () -> label("tip.heat", boiler.readout(BoilerMachine.HEAT) / 10)));
        live.child(hover(GLASS_X, GLASS_Y, GLASS_WIDTH, GLASS_HEIGHT,
                () -> label(boiler.isSuperheater() ? "tip.steam_in" : "tip.water", boiler.readout(BoilerMachine.SUPPLY) / 10)));

        live.child(power(boiler, sync));
        if (boiler.hasGrades()) {
            ButtonWidget<?> knob = press(boiler, sync, "grade", BoilerMachine::turnGrade);
            live.child(knob.size(CONTROL).pos(KNOB_X - 19, KNOB_Y - 19)
                    .background((ctx, x, y, w, h, theme) -> BoilerDeskPainter.knob(ctx.getGraphics(), x, y, boiler, knob.isHovering()))
                    .tooltipDynamic(tip -> tip.addLine(Text.of(label("tip.grade"))))
                    .tooltipAutoUpdate(true));
        }
        return desk.child(live.setEnabledIf(widget -> boiler.isFormed()));
    }

    static <T extends MultiblockControllerMachine & DeskOwner> ButtonWidget<?> power(T machine, PanelSyncManager sync) {
        ButtonWidget<?> power = press(machine, sync, "power", m -> m.setWorkingEnabled(!m.isWorkingEnabled()));
        return power.size(CONTROL).pos(CONTROL_X - CONTROL / 2, CONTROL_Y - CONTROL / 2)
                .background((ctx, x, y, w, h, theme) -> {
                    if ((Object) machine instanceof BoilerMachine boiler) BoilerDeskPainter.power(ctx.getGraphics(), x, y, boiler, power.isHovering());
                    else if ((Object) machine instanceof HeaterMachine bed) BedDeskPainter.power(ctx.getGraphics(), x, y, bed, power.isHovering());
                    else if ((Object) machine instanceof PrimitiveAlloyerMachine alloyer) AlloyerDeskPainter.power(ctx.getGraphics(), x, y, alloyer, power.isHovering());
                    else if ((Object) machine instanceof LargeBlastFurnaceMachine furnace) BlastDeskPainter.power(ctx.getGraphics(), x, y, furnace, power.isHovering());
                    else if ((Object) machine instanceof StirlingMachine engine) StirlingDeskPainter.power(ctx.getGraphics(), x, y, engine, power.isHovering());
                })
                .tooltipDynamic(tip -> tip.addLine(Text.of(label(machine.isWorkingEnabled() ? "tip.stop" : "tip.start"))))
                .tooltipAutoUpdate(true);
    }

    public static Component label(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }

    static ItemSlot slagSlot(NotifiableItemStackHandler slag) {
        return new ItemSlot().slot(new ModularSlot(slag.storage, 0).accessibility(false, true))
                .background((ctx, x, y, w, h, theme) -> BedDeskPainter.slot(ctx.getGraphics(), x, y)).pos(SLAG_X, SLAG_Y);
    }

    public static ParentWidget<?> hover(int x, int y, int width, int height, Supplier<Component> tip) {
        return new ParentWidget<>().size(width, height).pos(x, y).tooltipDynamic(lines -> lines.addLine(Text.of(tip.get()))).tooltipAutoUpdate(true);
    }

    /** {@code action} runs on the server. */
    public static <T extends MultiblockControllerMachine & DeskOwner> ButtonWidget<?> press(T machine, PanelSyncManager sync, String key, Consumer<T> action) {
        sync.syncValue("desk_" + key, 0, new InteractionSyncHandler().setOnMousePressed(mouse -> {
            if (machine.isRemote()) return;
            action.accept(machine);
            SoundEvent sound = key.equals("power") ? machine.control().sound.get() : (Object) machine instanceof FirePitMachine ? null : WFSounds.DESK_KNOB.get();
            if (sound != null) machine.getLevel().playSound(null, machine.getBlockPos(), sound, SoundSource.BLOCKS, 0.6F, 1);
        }));
        return new ButtonWidget<>().disableHoverThemeBackground(true).syncHandler("desk_" + key, 0);
    }
}
