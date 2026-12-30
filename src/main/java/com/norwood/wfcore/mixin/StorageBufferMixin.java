package com.norwood.wfcore.mixin;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.transfer.item.CustomItemStackHandler;
import com.gregtechceu.gtceu.common.machine.electric.BatteryBufferMachine;

import brachy.modularui.screen.RichTooltip;

import com.norwood.wfcore.power.storage.BufferAccess;
import com.norwood.wfcore.power.storage.PooledBatteryInventory;
import com.norwood.wfcore.power.storage.StorageTooltip;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BatteryBufferMachine.class, remap = false)
public abstract class StorageBufferMixin implements BufferAccess {

    @Shadow
    @Final
    @Mutable
    protected CustomItemStackHandler batteryInventory;

    @Shadow
    private void changeState(BatteryBufferMachine.State state) {
        throw new AssertionError();
    }

    @Override
    public void wfcore$state(BatteryBufferMachine.State state) {
        changeState(state);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void wfcore$pool(BlockEntityCreationInfo info, int tier, int inventorySize, long inputAmpsPerItem,
                             long outputAmps, CallbackInfo ci) {
        var pooled = new PooledBatteryInventory(inventorySize, (MetaMachine) (Object) this, tier, inputAmpsPerItem);
        pooled.setFilter(batteryInventory.getFilter());
        pooled.setOnContentsChanged(batteryInventory.getOnContentsChanged());
        batteryInventory = pooled;
    }

    @Inject(method = "getRichTooltip", at = @At("TAIL"))
    private void wfcore$wear(RichTooltip tooltip, CallbackInfo ci) {
        tooltip.addLine(StorageTooltip.buffer(((PooledBatteryInventory) batteryInventory).raw()));
    }
}
