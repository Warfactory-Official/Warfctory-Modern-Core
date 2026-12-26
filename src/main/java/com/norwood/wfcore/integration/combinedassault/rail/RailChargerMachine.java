package com.norwood.wfcore.integration.combinedassault.rail;

import java.util.List;
import java.util.function.BooleanSupplier;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.value.sync.PanelSyncManager;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.compat.FeCompat;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.wf.combinedassault.rail.station.Charging;

/** Accumulators its hatches fill between trains; the arm empties them into the electric locomotive under it. */
public class RailChargerMachine extends RailStationMachine implements Charging.Machine {

    static final String[][] SLICES = {
            {"      SSS", "       NN", "       NL", "       NL", "       NN", "         ", "         ", "         ", "         "},
            {"S     SSS", "F     FNN", "F     FNL", "F     FNL", "F     FNN", "F     FVV", "F     F  ", "TTTTTTT  ", "         "},
            {"S     SSS", "      PNN", "      PNL", "      PNL", "F     PNN", "      PVV", "F     P  ", "T##GPPT  ", "   G     "},
            {"S     SSS", "F     FNN", "F     FNL", "F     FNL", "F     FNN", "F     F  ", "F     F  ", "TTTTTTT  ", "         "},
            {"      SSS", "       TC", "         ", "         ", "         ", "         ", "         ", "         ", "         "}
    };
    /** EU. */
    private static final long CAPACITY = 1_000_000;
    /** Of the locomotive's own charging speed. */
    private static final int PACE = 4;

    @SaveField
    private long stored;
    private final Charging charging = new Charging();

    public RailChargerMachine(BlockEntityCreationInfo info) {
        super(info, SLICES, "GPNLV", IO.NONE);
    }

    @Override
    public Charging charging() {
        return charging;
    }

    long stored() {
        return stored;
    }

    @Override
    protected void work(int tier) {
        long in = Math.min(energy.getEnergyStored(), CAPACITY - stored);
        if (in > 0) {
            energy.removeEnergy(in);
            stored += in;
            setChanged();
        }
        powered = stored > 0;
        int ratio = FeCompat.ratio(false);
        int taken = charging.tick(getLevel(), middle(), lift(), FeCompat.toFe(stored, ratio), PACE, (double) stored / CAPACITY);
        if (taken > 0) {
            stored -= Math.min(stored, Math.ceilDiv(taken, ratio));
            setChanged();
        }
        if (taken > 0 || !charging.flowing()) {
            moved = taken / ratio;
        }
    }

    @Override
    protected boolean carHere() {
        return Charging.car(getLevel(), middle(), lift()) != null;
    }

    /** Also on unload: the accumulators keep their charge. */
    @Override
    protected void stop() {
        charging.drop();
    }

    @Override
    protected boolean takeChanged() {
        return charging.takeChanged();
    }

    @Override
    protected CompoundTag show() {
        return charging.save();
    }

    @Override
    protected void show(CompoundTag tag) {
        charging.load(tag);
    }

    @Override
    protected void tickModel() {
        charging.tickClient();
    }

    @Override
    protected void lines(List<IWidget> widgets, String key, BooleanSupplier formed, PanelSyncManager syncManager) {
        super.lines(widgets, key, formed, syncManager);
        widgets.add(WFMuiWidgets.conditionalLine(formed, () -> Component.translatable(key + "stored", Math.round(charging.filled() * 100))));
    }
}
