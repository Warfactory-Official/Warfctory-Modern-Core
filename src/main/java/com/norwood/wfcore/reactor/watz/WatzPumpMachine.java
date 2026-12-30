package com.norwood.wfcore.reactor.watz;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.server.level.ServerLevel;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.norwood.wfcore.reactor.SteamGrade;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Coolant pump on the middle of the top {@link WatzMachine segment}; the stack only reacts while it turns. */
public class WatzPumpMachine extends ReactorMachine {

    public static final String[][] SLICES = { { "S", "P" } };
    /**
     * Indices of {@link #readout}, of the stack below: STEAM in mB a tick, SEGMENTS 0 = no stack, ALERT as in {@link WatzMachine}, HEAT of the
     * hottest segment, WARN and DANGER in thousandths, RUNS 0 while it is stopped.
     */
    public static final int STEAM = 0, SEGMENTS = 1, ALERT = 2, HEAT = 3, WARN = 4, DANGER = 5, STARVED = 6, RUNS = 7;
    private static final int READOUTS = 8;

    @SaveField
    @SyncToClient
    private int setting = WatzMachine.PUMP_STEPS;
    @SyncToClient
    private boolean turning;
    @SyncToClient
    private int[] readout = new int[READOUTS];

    public WatzPumpMachine(BlockEntityCreationInfo info) {
        super(info, SLICES, "SP");
    }

    public int getSetting() {
        return setting;
    }

    public void setSetting(int setting) {
        this.setting = Math.clamp(setting, 0, WatzMachine.PUMP_STEPS);
        syncDataHolder.markClientSyncFieldDirty("setting");
    }

    int speed() {
        return isWorkingEnabled() ? setting : 0;
    }

    public int readout(int index) {
        return readout[index];
    }

    public boolean isTurning() {
        return turning;
    }

    void show(boolean turning, double steamed, int segments, int alert, double hottest, boolean starved, boolean runs) {
        int[] now = { (int) Math.round(steamed / SteamGrade.SUPERCRITICAL.euPerMb), segments, alert, (int) (1000 * hottest),
                (int) Math.round(1000 * WatzContent.HEAT_WARNING.get()), (int) Math.round(1000 * WatzContent.HEAT_ALARM.get()), starved ? 1 : 0, runs ? 1 : 0 };
        if (this.turning != turning) {
            this.turning = turning;
            syncDataHolder.markClientSyncFieldDirty("turning");
        }
        if (Arrays.equals(readout, now)) return;
        readout = now;
        syncDataHolder.markClientSyncFieldDirty("readout");
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        if (getOffsetTimer() % 20 == 0 && WatzMachine.at(level, getBlockPos().below(WatzMachine.HEIGHT)) == null) show(false, 0, 0, WatzMachine.FINE, 0, false, false);
    }

    @Override
    protected boolean isReacting() {
        return false;
    }

    @Override
    protected boolean showsRunning() {
        return turning;
    }

    @Override
    protected boolean inDanger() {
        return false;
    }

    @Override
    protected void melt(ServerLevel level) {}

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {}

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(new ParentWidget<>().size(WatzPumpDesk.WIDTH, WatzPumpDesk.HEIGHT).margin(4, 2)
                .child(WatzPumpDesk.build(this, syncManager))
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).pos(2, 4).setEnabledIf(box -> !isFormed())));
    }
}
