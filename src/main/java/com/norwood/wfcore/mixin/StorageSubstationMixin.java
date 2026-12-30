package com.norwood.wfcore.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.misc.EnergyContainerList;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.PowerSubstationMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.MaintenanceHatchPartMachine;
import com.gregtechceu.gtceu.config.ConfigHolder;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.api.widget.IWidget;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.value.sync.StringSyncValue;

import com.norwood.wfcore.power.storage.StorageTooltip;
import com.norwood.wfcore.power.storage.StorageTuning;
import com.norwood.wfcore.power.storage.SubstationBank;
import com.norwood.wfcore.power.storage.Wear;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value = PowerSubstationMachine.class, remap = false)
public abstract class StorageSubstationMixin {

    @Shadow
    @Final
    private PowerSubstationMachine.PowerStationEnergyBank energyBank;
    @Shadow
    private EnergyContainerList inputHatches;
    @Shadow
    private MaintenanceHatchPartMachine maintenance;

    @Inject(method = "formStructure", at = @At("HEAD"))
    private void wfcore$site(String substructureName, CallbackInfo ci) {
        MetaMachine machine = (MetaMachine) (Object) this;
        if (machine.getLevel() instanceof ServerLevel level) {
            ((SubstationBank) energyBank).wfcore$site(level, machine.getBlockPos());
        }
    }

    @Inject(method = "transferEnergyTick", at = @At("TAIL"))
    private void wfcore$upkeep(CallbackInfo ci) {
        if (((MetaMachine) (Object) this).getOffsetTimer() % 20 != 0) return;
        SubstationBank bank = (SubstationBank) energyBank;
        bank.wfcore$leak(20, wfcore$maintenanceFactor());
        bank.wfcore$settle();
    }

    @Redirect(method = "transferEnergyTick", at = @At(value = "INVOKE",
            target = "Lcom/gregtechceu/gtceu/common/machine/multiblock/electric/PowerSubstationMachine$PowerStationEnergyBank;fill(J)J"))
    private long wfcore$charge(PowerSubstationMachine.PowerStationEnergyBank bank, long amount) {
        double factor = ((SubstationBank) bank).wfcore$chargeFactor();
        if (factor < 1) {
            long rate = (long) (inputHatches.getInputVoltage() * inputHatches.getInputAmperage() * factor);
            amount = Math.min(amount, Math.max(1, rate));
        }
        return ((SubstationBank) bank).wfcore$charge(amount);
    }

    /** GT's passive drain is the first of the tick; the leak of {@link #wfcore$upkeep} replaces it. */
    @Redirect(method = "transferEnergyTick", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/gregtechceu/gtceu/common/machine/multiblock/electric/PowerSubstationMachine$PowerStationEnergyBank;drain(J)J"))
    private long wfcore$noPassiveDrain(PowerSubstationMachine.PowerStationEnergyBank bank, long amount) {
        return 0;
    }

    /** The window's passive drain line: the leak per tick. */
    @Inject(method = "getPassiveDrain", at = @At("HEAD"), cancellable = true)
    private void wfcore$leakPerTick(CallbackInfoReturnable<Long> cir) {
        cir.setReturnValue(Math.round(Wear.leak(energyBank.getStored().doubleValue(),
                StorageTuning.SUBSTATION_LEAK.get(), 1) * wfcore$maintenanceFactor()));
    }

    @Unique
    private double wfcore$maintenanceFactor() {
        if (maintenance == null || !ConfigHolder.INSTANCE.machines.enableMaintenance) return 1;
        return (1 + maintenance.getNumMaintenanceProblems()) * maintenance.getDurationMultiplier();
    }

    @Inject(method = "getWidgetsForDisplay", at = @At("RETURN"))
    private void wfcore$screen(PanelSyncManager syncManager, CallbackInfoReturnable<List<IWidget>> cir) {
        StringSyncValue wear = new StringSyncValue(
                () -> StorageTooltip.substation(((SubstationBank) energyBank).wfcore$wear()));
        syncManager.syncValue("wfcoreWear", wear);
        cir.getReturnValue().add(Text.dynamic(
                () -> Component.translatable("wfcore.power.storage.substation", wear.getStringValue())).asWidget());
        StringSyncValue loss = new StringSyncValue(
                () -> StorageTooltip.percent(StorageTuning.SUBSTATION_LOSS.get()));
        StringSyncValue leak = new StringSyncValue(
                () -> StorageTooltip.percent(StorageTuning.SUBSTATION_LEAK.get()));
        syncManager.syncValue("wfcoreLoss", loss);
        syncManager.syncValue("wfcoreLeak", leak);
        cir.getReturnValue().add(Text.dynamic(() -> (MutableComponent) StorageTooltip
                .substationLosses(loss.getStringValue(), leak.getStringValue())).asWidget());
    }
}
