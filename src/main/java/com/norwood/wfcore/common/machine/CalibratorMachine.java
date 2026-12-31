package com.norwood.wfcore.common.machine;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.BooleanSyncValue;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.radar.data.CalibratorData;

import java.util.List;

public class CalibratorMachine extends MultiblockControllerMachine implements IMuiMachine {

    private static final int REACH = 2;

    private boolean unloading;
    /** Game time a player placed the controller; 0 = placed by a drone or machine, never counts. */
    @SaveField
    private long placedAt;

    public CalibratorMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    public void placedByHand() {
        placedAt = getLevel().getGameTime();
        setChanged();
        if (isFormed()) {
            register();
        }
    }

    private void register() {
        if (placedAt > 0 && getLevel() instanceof ServerLevel serverLevel) {
            CalibratorData.get(serverLevel).add(getBlockPos(), placedAt);
            ControllerFront.show(this, true, false);
        }
    }

    private void deregister() {
        if (getLevel() instanceof ServerLevel serverLevel) {
            CalibratorData.get(serverLevel).remove(getBlockPos());
            ControllerFront.show(this, false, false);
        }
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        register();
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        BlockPos pos = getBlockPos();
        if (!unloading && getLevel().hasChunksAt(pos.offset(-REACH, 0, -REACH), pos.offset(REACH, 0, REACH))) {
            deregister();
        }
    }

    /** GT takes the structure apart on unload; the calibrator still stands. */
    @Override
    public void onUnload() {
        unloading = true;
        super.onUnload();
        unloading = false;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!isRemote() && isFormed()) {
            register();
        }
    }

    @Override
    public void onMachineDestroyed() {
        deregister();
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager,
                            UISettings settings) {
        mainWidget.child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).margin(4, 2));
    }

    @Override
    public List<IWidget> getWidgetsForDisplay(PanelSyncManager syncManager) {
        List<IWidget> widgets = super.getWidgetsForDisplay(syncManager);
        BooleanSyncValue isFormedSync = syncManager.getOrCreateSyncHandler("isFormed", BooleanSyncValue.class,
                () -> new BooleanSyncValue(this::isFormed));

        widgets.add(Text.lang("wfcore.machine.satellite_distance_calibrator.name").asWidget());
        BooleanSyncValue byHand = syncManager.getOrCreateSyncHandler("byHand", BooleanSyncValue.class,
                () -> new BooleanSyncValue(() -> placedAt > 0));
        widgets.add(Text.dynamic(() -> isFormedSync.getBoolValue() && !byHand.getBoolValue() ?
                Component.translatable("wfcore.gui.calibrator.not_by_hand") : getStatusText(isFormedSync.getBoolValue())).asWidget());
        widgets.add(Text.lang("wfcore.gui.calibrator.hint").asWidget());
        return widgets;
    }

    private Component getStatusText(boolean formed) {
        if (!formed) {
            return Component.literal("§cIncomplete structure");
        }
        return Component.literal(String.format("§aOnline §7(%d, %d, %d)",
                getBlockPos().getX(), getBlockPos().getY(), getBlockPos().getZ()));
    }
}
