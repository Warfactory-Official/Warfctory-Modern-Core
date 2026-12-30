package com.norwood.wfcore.common.machine;

import com.gregtechceu.gtceu.api.capability.IControllable;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.misc.EnergyContainerList;
import com.gregtechceu.gtceu.api.transfer.fluid.FluidHandlerList;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.BooleanSyncValue;
import brachy.modularui.value.sync.LongSyncValue;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.power.climate.Climate;
import com.norwood.wfcore.power.climate.ClimateMath;
import com.norwood.wfcore.power.climate.ClimateSettings;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Large Transformer: DC redistribution between energy hatches (heatless), plus optional DC <-> AC conversion
 * through AC converter hatches. Conversion efficiency falls with temperature ({@link TransformerHeat}); coolant
 * in an input fluid hatch buys it back.
 */
public class LargeTransformerMachine extends MultiblockControllerMachine
                                     implements IControllable, IMuiMachine {


    private final TransformerRig rig = new TransformerRig();

    public static final byte STATUS_OK = TransformerRig.STATUS_OK;
    public static final byte STATUS_NO_SINK = TransformerRig.STATUS_NO_SINK;
    public static final byte STATUS_AC_FULL = TransformerRig.STATUS_AC_FULL;
    public static final byte STATUS_TRIPPED = TransformerRig.STATUS_TRIPPED;

    @SaveField
    @SyncToClient
    private boolean isWorkingEnabled = true;
    @SaveField
    @SyncToClient
    private boolean isActive;
    @SyncToClient
    private long convertedEUt;
    @SyncToClient
    private byte status = STATUS_OK;
    @SaveField
    @SyncToClient
    private int temperatureDeciK;
    @SyncToClient
    private int site;
    @SyncToClient
    private int etaPermille = (int) (TransformerHeat.ETA_MAX * 1000);
    @SyncToClient
    private int heatInCenti;
    @SyncToClient
    private int heatOutCenti;
    @Nullable
    private TickableSubscription tickSub;
    private static final int READOUT_TICKS = 10;
    private int sinceReadout = READOUT_TICKS;
    @Nullable
    private Readout sent;

    private record Readout(boolean active, long converted, byte status, int temperature, int eta, int heatIn, int heatOut) {}

    public LargeTransformerMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    //////////////////// structure lifecycle ////////////////////

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        List<IEnergyContainer> inputs = new ArrayList<>();
        List<IEnergyContainer> outputs = new ArrayList<>();
        List<IFluidHandler> coolant = new ArrayList<>();

        for (MultiblockPartMachine part : getParts()) {
            if (part instanceof ACHatchPartMachine ac) {
                if (ac.isOutput()) {
                    rig.acOut = ac;
                } else {
                    rig.acIn = ac;
                }
                continue;
            }
            for (var handlerList : part.getRecipeHandlers()) {
                IO io = handlerList.getHandlerIO();
                handlerList.getCapability(EURecipeCapability.CAP).stream()
                        .filter(IEnergyContainer.class::isInstance)
                        .map(IEnergyContainer.class::cast)
                        .forEach(c -> {
                            if (io.support(IO.IN)) {
                                inputs.add(c);
                            } else if (io.support(IO.OUT)) {
                                outputs.add(c);
                            }
                        });
                if (io.support(IO.IN)) {
                    handlerList.getCapability(FluidRecipeCapability.CAP).stream()
                            .filter(IFluidHandler.class::isInstance)
                            .map(IFluidHandler.class::cast)
                            .forEach(coolant::add);
                }
            }
        }

        rig.powerInput = new EnergyContainerList(inputs);
        rig.powerOutput = new EnergyContainerList(outputs);
        rig.coolantInput = new FluidHandlerList(coolant);
        if (!isRemote()) {
            double ambient = Climate.ambient(getLevel(), getBlockPos());
            rig.heat.ambient(ClimateMath.transformerAir(ambient, ClimateSettings.TRANSFORMER_REFERENCE.get(),
                    TransformerHeat.T_AMB, ClimateSettings.TRANSFORMER_PER_DEGREE.get()));
            rig.heat.set(temperatureDeciK / 10.0);
            site = (int) Math.round(ambient);
            syncDataHolder.markClientSyncFieldDirty("site");
            tickSub = subscribeServerTick(tickSub, this::tickTransformer);
        }
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        rig.powerInput = new EnergyContainerList(new ArrayList<>());
        rig.powerOutput = new EnergyContainerList(new ArrayList<>());
        rig.coolantInput = null;
        rig.acIn = null;
        rig.acOut = null;
        deactivate();
        if (tickSub != null) {
            tickSub.unsubscribe();
            tickSub = null;
        }
    }

    //////////////////// conversion ////////////////////

    protected void tickTransformer() {
        if (isRemote() || !isFormed()) {
            deactivate();
            return;
        }
        rig.tick(isWorkingEnabled);
        isActive = rig.converted > 0;
        convertedEUt = rig.converted;
        status = rig.status;
        temperatureDeciK = (int) Math.round(rig.heat.temperature() * 10);
        etaPermille = (int) Math.round(rig.heat.eta() * 1000);
        heatInCenti = (int) Math.round(rig.heatIn * 100);
        heatOutCenti = (int) Math.round((rig.heat.airLoss() + rig.heatCooled) * 100);
        sendReadout();
    }

    private void sendReadout() {
        if (++sinceReadout < READOUT_TICKS) return;
        Readout now = new Readout(isActive, convertedEUt, status, temperatureDeciK, etaPermille, heatInCenti,
                heatOutCenti);
        if (now.equals(sent)) return;
        if (sent == null || sent.active != now.active) syncDataHolder.markClientSyncFieldDirty("isActive");
        if (sent == null || sent.converted != now.converted) syncDataHolder.markClientSyncFieldDirty("convertedEUt");
        if (sent == null || sent.status != now.status) syncDataHolder.markClientSyncFieldDirty("status");
        if (sent == null || sent.temperature != now.temperature) syncDataHolder.markClientSyncFieldDirty("temperatureDeciK");
        if (sent == null || sent.eta != now.eta) syncDataHolder.markClientSyncFieldDirty("etaPermille");
        if (sent == null || sent.heatIn != now.heatIn) syncDataHolder.markClientSyncFieldDirty("heatInCenti");
        if (sent == null || sent.heatOut != now.heatOut) syncDataHolder.markClientSyncFieldDirty("heatOutCenti");
        sent = now;
        sinceReadout = 0;
    }

    /** Hatch breaker reset refused while over {@code T_max}. */
    boolean mayReset() {
        return !rig.heat.overheated();
    }

    private void deactivate() {
        sent = null;
        if (isActive) {
            isActive = false;
            syncDataHolder.markClientSyncFieldDirty("isActive");
        }
    }

    //////////////////// IControllable ////////////////////

    @Override
    public boolean isWorkingEnabled() {
        return isWorkingEnabled;
    }

    @Override
    public void setWorkingEnabled(boolean workingEnabled) {
        if (this.isWorkingEnabled != workingEnabled) {
            this.isWorkingEnabled = workingEnabled;
            syncDataHolder.markClientSyncFieldDirty("isWorkingEnabled");
        }
    }

    //////////////////// UI ////////////////////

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
        // powerInput is rebuilt in formStructure, which is server-only, so the client's copy is always an
        // empty EnergyContainerList. The status flags below are @SyncToClient and can be read directly.
        LongSyncValue inputVoltage = syncManager.getOrCreateSyncHandler("inputVoltage", LongSyncValue.class,
                () -> new LongSyncValue(() -> rig.powerInput.getInputVoltage()));

        widgets.add(WFMuiWidgets.unformedWarning(this, syncManager));
        widgets.add(WFMuiWidgets.energyUsageLine(isFormedSync::getBoolValue, () -> isActive,
                inputVoltage::getLongValue));
        widgets.add(WFMuiWidgets.conditionalLine(() -> isFormedSync.getBoolValue() && isActive,
                () -> Component.translatable("wfcore.gui.transformer.converting", convertedEUt)));
        widgets.add(WFMuiWidgets.conditionalLine(isFormedSync::getBoolValue,
                () -> Component.translatable("wfcore.power.climate.site", site)));
        widgets.add(WFMuiWidgets.conditionalLine(isFormedSync::getBoolValue,
                () -> Component.translatable("wfcore.gui.transformer.heat", temperatureDeciK / 10.0,
                        etaPermille / 10.0)));
        widgets.add(WFMuiWidgets.conditionalLine(isFormedSync::getBoolValue,
                () -> Component.translatable("wfcore.gui.transformer.heat_flow", heatInCenti / 100.0,
                        heatOutCenti / 100.0)));
        widgets.add(WFMuiWidgets.conditionalLine(
                () -> isFormedSync.getBoolValue() && status == STATUS_TRIPPED,
                () -> Component.translatable("wfcore.gui.transformer.tripped")));
        widgets.add(WFMuiWidgets.conditionalLine(
                () -> isFormedSync.getBoolValue() && !isActive && status == STATUS_NO_SINK,
                () -> Component.translatable("wfcore.gui.transformer.no_sink")));
        widgets.add(WFMuiWidgets.conditionalLine(
                () -> isFormedSync.getBoolValue() && !isActive && status == STATUS_AC_FULL,
                () -> Component.translatable("wfcore.gui.transformer.ac_full")));
        widgets.add(WFMuiWidgets.workingStatusLine(isFormedSync::getBoolValue, () -> isWorkingEnabled,
                () -> isActive));
        return widgets;
    }
}
