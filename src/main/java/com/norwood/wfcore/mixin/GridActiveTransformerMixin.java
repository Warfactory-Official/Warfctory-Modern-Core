package com.norwood.wfcore.mixin;

import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.ActiveTransformerMachine;

import com.norwood.wfcore.power.grid.FlowMeter;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ActiveTransformerMachine.class, remap = false)
public abstract class GridActiveTransformerMixin implements FlowMeter {

    @Shadow
    private IEnergyContainer powerInput;

    @SyncToClient
    private int wfcore$load;
    @Unique
    private TickableSubscription wfcore$meter;

    @Inject(method = "formStructure", at = @At("TAIL"))
    private void wfcore$start(String substructureName, CallbackInfo ci) {
        MetaMachine machine = (MetaMachine) (Object) this;
        if (!machine.isRemote()) wfcore$meter = machine.subscribeServerTick(wfcore$meter, this::wfcore$measure);
    }

    @Inject(method = "invalidateStructure", at = @At("TAIL"))
    private void wfcore$stop(String name, CallbackInfo ci) {
        if (wfcore$meter != null) wfcore$meter.unsubscribe();
        wfcore$meter = null;
        wfcore$set(0);
    }

    @Unique
    private void wfcore$measure() {
        if (((MetaMachine) (Object) this).getOffsetTimer() % 20 != 0) return;
        long in = powerInput.getInputPerSec();
        double rating = 20.0 * powerInput.getInputVoltage() * powerInput.getInputAmperage();
        wfcore$set(in <= 0 || rating <= 0 ? 0 : (int) Math.clamp(Math.round(100 * in / rating), 1, 100));
    }

    @Unique
    private void wfcore$set(int load) {
        if (load == wfcore$load) return;
        wfcore$load = load;
        ((MetaMachine) (Object) this).getSyncDataHolder().markClientSyncFieldDirty("wfcore$load");
    }

    @Override
    public int wfcore$load() {
        return wfcore$load;
    }
}
