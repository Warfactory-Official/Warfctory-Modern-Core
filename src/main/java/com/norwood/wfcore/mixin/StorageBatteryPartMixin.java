package com.norwood.wfcore.mixin;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.common.block.BatteryBlock;

import com.norwood.wfcore.power.storage.StorageTuning;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BatteryBlock.BatteryPartType.class, remap = false)
public abstract class StorageBatteryPartMixin {

    @Shadow
    @Final
    private int tier;

    @Inject(method = "getCapacity", at = @At("HEAD"), cancellable = true)
    private void wfcore$size(CallbackInfoReturnable<Long> cir) {
        if (tier < 0) return;
        double capacity = GTValues.V[tier] * StorageTuning.SUBSTATION_AMPS.get() *
                StorageTuning.SUBSTATION_TICKS.get() / StorageTuning.SUBSTATION_BLOCKS.get();
        cir.setReturnValue((long) capacity);
    }
}
