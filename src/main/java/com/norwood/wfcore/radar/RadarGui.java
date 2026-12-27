package com.norwood.wfcore.radar;

import static com.norwood.wfcore.integration.combinedassault.drone.DroneScreen.*;

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import com.gregtechceu.gtceu.common.mui.GTGuiTextures;
import com.gregtechceu.gtceu.utils.FormattingUtil;
import com.norwood.wfcore.common.machine.RadarMachine;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.drawable.Rectangle;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.utils.Alignment;
import brachy.modularui.value.sync.IntSyncValue;
import brachy.modularui.value.sync.LongSyncValue;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.value.sync.StringSyncValue;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ListWidget;
import brachy.modularui.widgets.SlotGroupWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;

public final class RadarGui {

    private static final String KEY = "wfcore.gui.radar.";
    private static final int W = 356, FULL = W - 16, LEFT_W = 162, SIDE_X = 8 + LEFT_W + 4, SIDE = W - 8 - SIDE_X;
    private static final int STATUS_Y = 29, STATUS_H = 46, MID_Y = STATUS_Y + STATUS_H + 4, MID_H = 80;
    private static final int LOW_Y = MID_Y + MID_H + 4, LOW_H = 76;
    private static final String[] BEARINGS = { "e", "se", "s", "sw", "w", "nw", "n", "ne" };
    /** Bits of the placed mask. */
    private static final int MAX_TARGETS = 32;

    private RadarGui() {}

    public static ModularPanel<?> build(RadarMachine radar, PanelSyncManager sync) {
        boolean deep = radar.profile().deepScanner;
        StringSyncValue status = sync.getOrCreateSyncHandler("status", StringSyncValue.class,
                () -> new StringSyncValue(radar::statusKey));
        LongSyncValue stored = sync.getOrCreateSyncHandler("stored", LongSyncValue.class,
                () -> new LongSyncValue(radar::getBufferedEnergy));
        LongSyncValue capacity = sync.getOrCreateSyncHandler("capacity", LongSyncValue.class,
                () -> new LongSyncValue(radar::getEnergyBuffer));
        IntSyncValue cwu = sync.getOrCreateSyncHandler("cwu", IntSyncValue.class,
                () -> new IntSyncValue(radar::getAvailableCWUt));

        ModularPanel<?> panel = panel(deep ? "deep_scanner" : "radar", radar, W,
                deep ? LOW_Y + 4 : LOW_Y + LOW_H + 8);
        panel.child(status(radar, status));
        panel.child(supply(radar, stored, capacity, cwu));
        if (deep) {
            panel.child(finds(radar));
        } else {
            panel.child(calibrators(radar));
            panel.child(SlotGroupWidget.playerInventory(false).pos(8, LOW_Y));
            panel.child(controls(radar));
        }
        return panel;
    }

    private static ParentWidget<?> status(RadarMachine radar, StringSyncValue status) {
        ParentWidget<?> glass = glass(8, STATUS_Y, FULL, STATUS_H);
        int in = FULL - 12;
        IntSupplier tone = () -> tone(status.getValue());
        glass.child(text(() -> radar.statusText(status.getValue()), tone).scale(1.4f).pos(6, 6).size(in, 13));
        glass.child(bar(in, 6, () -> radar.isFinished() ? 1 : radar.isScanning() ? radar.getProgressPercent() / 100 : 0,
                tone).pos(6, 23));
        glass.child(text(() -> radar.isScanning()
                ? Component.translatable(KEY + "progress", (int) radar.getProgressPercent()) : Component.empty(), TEXT)
                .pos(6, 33).size(in / 2, 9));
        glass.child(text(() -> time(radar), DIM).alignment(Alignment.CenterRight).pos(6 + in / 2, 33).size(in / 2, 9));
        return glass;
    }

    private static int tone(String status) {
        return switch (status) {
            case "scanning", "ready", "saved", "sent" -> OK;
            case "insert_stick", "new_session", "place_calibrators" -> WARN;
            default -> ERR;
        };
    }

    private static Component time(RadarMachine radar) {
        if (radar.getEnergyDrawPerTick() == 0) {
            return Component.empty();
        }
        int ticks = radar.getScanDurationTicks() - (radar.isScanning() ? radar.getScanProgress() : 0);
        int seconds = (ticks + 19) / 20;
        return Component.translatable(KEY + (radar.isScanning() ? "time_left" : "time_full"), seconds / 60,
                String.format("%02d", seconds % 60));
    }

    private static ParentWidget<?> supply(RadarMachine radar, LongSyncValue stored, LongSyncValue capacity,
                                          IntSyncValue cwu) {
        ParentWidget<?> plate = plate(8, MID_Y, LEFT_W, MID_H);
        int in = LEFT_W - 12;
        BooleanSupplier powered = () -> stored.getLongValue() >= radar.getEnergyDrawPerTick() && radar.getEnergyDrawPerTick() > 0;
        IntSupplier power = () -> powered.getAsBoolean() ? OK : ERR;
        plate.child(lang(KEY + "power", DIM).pos(6, 6));
        plate.child(text(() -> radar.getEnergyDrawPerTick() == 0 ? Component.empty() : Component.translatable(KEY + "power.value",
                number(Math.min(stored.getLongValue(), radar.getEnergyDrawPerTick())), number(radar.getEnergyDrawPerTick())),
                () -> powered.getAsBoolean() ? TEXT : ERR).alignment(Alignment.CenterRight).pos(LEFT_W - 116, 6).size(110, 9));
        plate.child(bar(in, 4, () -> capacity.getLongValue() == 0 ? 0 : (double) stored.getLongValue() / capacity.getLongValue(),
                power).pos(6, 17));
        plate.child(text(() -> Component.translatable(KEY + "buffer", compact(stored.getLongValue()),
                compact(capacity.getLongValue())), DIM).scale(0.85f).pos(6, 24).size(in, 8));
        int total = 64;
        if (!radar.profile().deepScanner) {
            BooleanSupplier enough = () -> cwu.getIntValue() >= radar.getRequiredCWUt();
            plate.child(lang(KEY + "computing", DIM).pos(6, 38));
            plate.child(text(() -> Component.translatable(KEY + "computing.value", number(cwu.getIntValue()),
                    number(radar.getRequiredCWUt())), () -> enough.getAsBoolean() ? TEXT : ERR)
                    .alignment(Alignment.CenterRight).pos(LEFT_W - 106, 38).size(100, 9));
            plate.child(bar(in, 4, () -> (double) cwu.getIntValue() / Math.max(1, radar.getRequiredCWUt()),
                    () -> enough.getAsBoolean() ? OK : ERR).pos(6, 49));
        } else {
            total = 38;
        }
        plate.child(text(() -> radar.getEnergyDrawPerTick() == 0 ? Component.empty()
                : Component.translatable(KEY + (radar.profile().deepScanner ? "total.power" : "total"),
                        compact(radar.getTotalEnergyCost()), compact(radar.getTotalComputationCost())), DIM)
                .scale(0.85f).pos(6, total).size(in, 8));
        return plate;
    }

    private static ParentWidget<?> calibrators(RadarMachine radar) {
        ParentWidget<?> glass = glass(SIDE_X, MID_Y, SIDE, MID_H);
        glass.child(lang(KEY + "calibrators", TEXT).pos(6, 6));
        glass.child(text(() -> radar.hasSession()
                ? Component.translatable(KEY + "calibrators.placed", radar.getPlacedCount(), radar.getSessionTargetCount())
                : Component.empty(), () -> radar.allCalibratorsPlaced() ? OK : WARN)
                .alignment(Alignment.CenterRight).pos(SIDE - 96, 6).size(90, 9));
        glass.child(text(() -> radar.hasSession() ? Component.empty()
                : Component.translatable(KEY + "calibrators.none"), DIM).scale(0.85f).pos(6, 20).size(SIDE - 12, 30));
        ListWidget<IWidget, ?> list = new ListWidget<>();
        list.pos(6, 19).size(SIDE - 12, MID_H - 24).collapseDisabledChildren();
        for (int i = 0; i < MAX_TARGETS; i++) {
            list.child(target(radar, i));
        }
        glass.child(list);
        return glass;
    }

    private static ParentWidget<?> target(RadarMachine radar, int index) {
        int w = SIDE - 18;
        BooleanSupplier shown = () -> index < radar.getSessionTargetCount() && index < radar.getSessionTargets().length;
        Rectangle placed = new Rectangle().color(OK), missing = new Rectangle().color(ERR).hollow(1f);
        return new ParentWidget<>().size(w, 11).setEnabledIf(widget -> shown.getAsBoolean())
                .child(new ParentWidget<>().pos(0, 1).size(6, 6).background((ctx, x, y, bw, bh, theme) ->
                        (radar.isPlaced(index) ? placed : missing).draw(ctx, x, y, bw, bh, theme)))
                .child(text(() -> shown.getAsBoolean() ? Component.translatable(KEY + "target",
                        RadarSession.unpackX(radar.getSessionTargets()[index]),
                        RadarSession.unpackZ(radar.getSessionTargets()[index])) : Component.empty(), TEXT)
                        .scale(0.85f).pos(10, 1).size(w - 56, 8))
                .child(text(() -> shown.getAsBoolean() ? away(radar.getBlockPos(), radar.getSessionTargets()[index])
                        : Component.empty(), DIM).scale(0.85f).alignment(Alignment.CenterRight).pos(w - 54, 1).size(54, 8));
    }

    private static Component away(BlockPos from, long target) {
        double dx = RadarSession.unpackX(target) - from.getX(), dz = RadarSession.unpackZ(target) - from.getZ();
        double angle = (Math.toDegrees(Math.atan2(dz, dx)) + 360) % 360;
        return Component.translatable(KEY + "away", String.format("%.1f", Math.hypot(dx, dz) / 1000),
                Component.translatable(KEY + "bearing." + BEARINGS[(int) Math.round(angle / 45) % 8]));
    }

    private static ParentWidget<?> controls(RadarMachine radar) {
        ParentWidget<?> plate = plate(SIDE_X, LOW_Y, SIDE, LOW_H);
        plate.child(new ItemSlot().slot(new ModularSlot(radar.getStickStorage(), 0) {

            @Override
            public boolean mayPickup(Player player) {
                return !radar.isScanning() && super.mayPickup(player);
            }
        }.singletonSlotGroup(0)).background(GTGuiTextures.SLOT).pos(6, 8));
        plate.child(lang(KEY + "stick", TEXT).pos(30, 8));
        plate.child(text(() -> Component.translatable(KEY + (radar.isScanning() ? "stick.locked" : "stick.hint")), DIM)
                .scale(0.85f).pos(30, 19).size(SIDE - 34, 8));
        int w = (SIDE - 16) / 2, y = LOW_H - 26;
        plate.child(scan(radar, w).pos(6, y).setEnabledIf(widget -> radar.isScanning() || radar.hasSession()));
        plate.child(button(Component.translatable(KEY + "initiate_session"), w, 20, radar.isRemote(), radar::initiateSession)
                .pos(10 + w, y).setEnabledIf(widget -> !radar.isScanning() && !radar.hasSession() && radar.getEnergyDrawPerTick() > 0));
        plate.child(button(Component.translatable(KEY + "cancel_session"), w, 20, radar.isRemote(), radar::cancelSession)
                .pos(10 + w, y).setEnabledIf(widget -> !radar.isScanning() && radar.hasSession()));
        return plate;
    }

    private static ParentWidget<?> finds(RadarMachine radar) {
        ParentWidget<?> glass = glass(SIDE_X, MID_Y, SIDE, MID_H);
        glass.child(lang(KEY + "finds", TEXT).pos(6, 6));
        glass.child(text(() -> Component.translatable(KEY + (radar.isFinished() ? "finds.sent" : "finds.pending")),
                () -> radar.isFinished() ? OK : DIM).scale(0.85f).pos(6, 19).size(SIDE - 12, 28));
        glass.child(scan(radar, SIDE - 12).pos(6, MID_H - 26));
        return glass;
    }

    private static ParentWidget<?> scan(RadarMachine radar, int width) {
        boolean remote = radar.isRemote();
        return new ParentWidget<>().size(width, 20)
                .child(button(Component.translatable(KEY + "start_scan"), width, 20, remote, radar::startScan)
                        .setEnabledIf(widget -> !radar.isScanning()))
                .child(button(Component.translatable(KEY + "stop_scan"), width, 20, remote, radar::stopScan)
                        .setEnabledIf(widget -> radar.isScanning()));
    }

    private static String number(long value) {
        return FormattingUtil.formatNumbers(value);
    }

    private static String compact(long v) {
        if (v < 1_000L) {
            return Long.toString(v);
        }
        if (v < 1_000_000L) {
            return String.format("%.1fk", v / 1_000.0);
        }
        if (v < 1_000_000_000L) {
            return String.format("%.1fM", v / 1_000_000.0);
        }
        return String.format("%.1fG", v / 1_000_000_000.0);
    }
}
