package com.norwood.wfcore.power.heat;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;
import brachy.modularui.widgets.slot.SlotGroup;

import net.minecraft.network.chat.Component;

import com.norwood.wfcore.power.heat.client.BedDeskPainter;

import java.util.function.Supplier;

import static com.norwood.wfcore.power.heat.BoilerDesk.*;

/** A heating bed's own window: heat gauge, a look into the fire, fuel and the steps of its level. */
public final class BedDesk {

    public static final int FIRE_X = 88, FIRE_Y = 9, FIRE_WIDTH = 74, FIRE_HEIGHT = 68, STEPS_Y = 102, STEPS_HEIGHT = 20, TURN_Y = 126, TURN_WIDTH = 35,
            TURN_HEIGHT = 14, FUEL_X = 97, FUEL_Y = 103, THERMOSTAT_Y = 62, THERMOSTAT_HEIGHT = 15;
    /** The electric bed's two displays: heat on the left, stored heat over power on the right. */
    public static final int LCD_X = 13, LCD_Y = 9, LCD_WIDTH = 68, LCD_HEIGHT = 68, SIDE_X = 168, SIDE_WIDTH = 62, SIDE_HEIGHT = 42;

    private BedDesk() {}

    /** Left edge of step {@code level}, counted from 1; one past the last is the right end. */
    public static int step(int level, int most) {
        return FIRE_X + (level - 1) * FIRE_WIDTH / most;
    }

    static ParentWidget<?> build(HeaterMachine bed, PanelSyncManager sync) {
        ParentWidget<?> desk = new ParentWidget<>().size(WIDTH, HEIGHT)
                .background((ctx, x, y, w, h, theme) -> BedDeskPainter.paint(ctx.getGraphics(), x, y, bed));
        ParentWidget<?> live = new ParentWidget<>().size(WIDTH, HEIGHT);
        live.child(hover(PRESSURE_X - BIG, BIG_Y - BIG, 2 * BIG, 2 * BIG,
                () -> label("bed.tip.heat", bed.readout(HeaterMachine.MADE), bed.readout(HeaterMachine.LIMIT))));
        Supplier<Component> stored = () -> label("bed.tip.stored", bed.readout(HeaterMachine.STORED) / 10),
                fuel = () -> label("bed.tip." + bed.kind.fuel, bed.readout(HeaterMachine.FUEL) / 10);
        if (bed.kind == HeatBed.ELECTRIC) {
            live.child(hover(SIDE_X, LCD_Y, SIDE_WIDTH, SIDE_HEIGHT, stored));
            live.child(hover(SIDE_X, LCD_Y + SIDE_HEIGHT, SIDE_WIDTH, SIDE_HEIGHT, fuel));
        } else {
            live.child(hover(HEAT_X - SMALL, HEAT_Y - SMALL, 2 * SMALL, 2 * SMALL, stored));
            live.child(hover(GLASS_X, GLASS_Y, GLASS_WIDTH, GLASS_HEIGHT, fuel));
        }

        if (bed instanceof ElectricHeaterMachine electric) {
            for (int by : new int[] { -ElectricHeaterMachine.DEGREES, ElectricHeaterMachine.DEGREES }) {
                live.child(press(electric, sync, by < 0 ? "cooler" : "hotter", b -> b.setThermostat(b.getThermostat() + by)).size(FIRE_WIDTH / 2, THERMOSTAT_HEIGHT)
                        .pos(by < 0 ? FIRE_X : FIRE_X + FIRE_WIDTH / 2, THERMOSTAT_Y)
                        .background((ctx, x, y, w, h, theme) -> {})
                        .tooltip(tip -> tip.addLine(Text.of(label(by < 0 ? "bed.tip.cooler" : "bed.tip.hotter")))));
            }
        }
        live.child(power(bed, sync));
        int most = bed.maxLevel();
        if (bed instanceof FirePitMachine pit) {
            pit(live, pit, sync);
            return desk.child(live.setEnabledIf(widget -> bed.isFormed()));
        }
        for (int i = 1; i <= most; i++) {
            int level = i;
            live.child(press(bed, sync, "level" + i, b -> b.setLevelSetting(level)).size(step(i + 1, most) - step(i, most), STEPS_HEIGHT).pos(step(i, most), STEPS_Y)
                    .background((ctx, x, y, w, h, theme) -> {})
                    .tooltip(tip -> tip.addLine(Text.of(label("bed.tip.level", level)))));
        }
        live.child(turn(bed, sync, "less", -1).pos(FIRE_X, TURN_Y));
        live.child(turn(bed, sync, "more", 1).pos(FIRE_X + FIRE_WIDTH - TURN_WIDTH, TURN_Y));
        return desk.child(live.setEnabledIf(widget -> bed.isFormed()));
    }

    /** The cover slides over the fire where the player clicks; fuel lies below it. */
    private static void pit(ParentWidget<?> live, FirePitMachine pit, PanelSyncManager sync) {
        int most = pit.maxLevel(), wide = FIRE_WIDTH / (most + 1);
        for (int i = 0; i <= most; i++) {
            int level = i;
            live.child(press(pit, sync, "level" + i, b -> b.setLevelSetting(level)).size(wide, FIRE_HEIGHT).pos(FIRE_X + 2 + i * wide, FIRE_Y)
                    .background((ctx, x, y, w, h, theme) -> {})
                    .tooltip(tip -> tip.addLine(Text.of(label("bed.tip.air", level, most)))));
        }
        SlotGroup group = new SlotGroup("pit_fuel", FirePitMachine.SLOTS, true);
        sync.registerSlotGroup(group);
        for (int i = 0; i < FirePitMachine.SLOTS; i++) {
            live.child(new ItemSlot().slot(new ModularSlot(pit.fuels.storage, i).filter(FireboxMachine::burns).slotGroup(group))
                    .background((ctx, x, y, w, h, theme) -> BedDeskPainter.slot(ctx.getGraphics(), x, y))
                    .pos(FUEL_X + 19 * i, FUEL_Y));
        }
        live.child(turn(pit, sync, "less", -1).pos(FIRE_X, TURN_Y));
        live.child(turn(pit, sync, "more", 1).pos(FIRE_X + FIRE_WIDTH - TURN_WIDTH, TURN_Y));
    }

    private static ButtonWidget<?> turn(HeaterMachine bed, PanelSyncManager sync, String key, int by) {
        ButtonWidget<?> button = press(bed, sync, key, b -> b.setLevelSetting(b.getLevelSetting() + by));
        return button.size(TURN_WIDTH, TURN_HEIGHT)
                .background((ctx, x, y, w, h, theme) -> BedDeskPainter.turn(ctx.getGraphics(), x, y, by > 0, button.isHovering()));
    }
}
