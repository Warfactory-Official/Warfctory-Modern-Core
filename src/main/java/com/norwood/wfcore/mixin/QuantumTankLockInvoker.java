package com.norwood.wfcore.mixin;

import net.neoforged.neoforge.fluids.FluidStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.gregtechceu.gtceu.common.machine.storage.QuantumTankMachine;

@Mixin(value = QuantumTankMachine.class, remap = false)
public interface QuantumTankLockInvoker {

    @Invoker("setLocked")
    void wfcore$setLocked(FluidStack fluid);
}
