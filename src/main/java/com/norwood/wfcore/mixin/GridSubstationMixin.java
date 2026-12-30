package com.norwood.wfcore.mixin;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.PowerSubstationMachine;

import com.norwood.wfcore.power.grid.ChargeGauge;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.math.BigInteger;

@Mixin(value = PowerSubstationMachine.class, remap = false)
public abstract class GridSubstationMixin implements ChargeGauge {

    @Shadow
    @Final
    private PowerSubstationMachine.PowerStationEnergyBank energyBank;

    @SaveField
    @SyncToClient
    private int wfcore$charge;

    @Inject(method = "transferEnergyTick", at = @At("TAIL"))
    private void wfcore$gauge(CallbackInfo ci) {
        MetaMachine machine = (MetaMachine) (Object) this;
        if (machine.getOffsetTimer() % 20 != 0) return;
        BigInteger capacity = energyBank.getCapacity();
        int charge = capacity.signum() == 0 ? 0 :
                (int) Math.round(100 * energyBank.getStored().doubleValue() / capacity.doubleValue());
        if (charge == wfcore$charge) return;
        wfcore$charge = charge;
        machine.getSyncDataHolder().markClientSyncFieldDirty("wfcore$charge");
    }

    @Override
    public int wfcore$charge() {
        return wfcore$charge;
    }
}
