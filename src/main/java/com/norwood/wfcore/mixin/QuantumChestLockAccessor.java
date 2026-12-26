package com.norwood.wfcore.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.gregtechceu.gtceu.api.transfer.item.CustomItemStackHandler;
import com.gregtechceu.gtceu.common.machine.storage.QuantumChestMachine;

@Mixin(value = QuantumChestMachine.class, remap = false)
public interface QuantumChestLockAccessor {

    @Accessor("lockedItem")
    CustomItemStackHandler wfcore$lockedItem();
}
