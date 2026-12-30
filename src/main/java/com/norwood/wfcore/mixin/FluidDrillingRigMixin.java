package com.norwood.wfcore.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.FluidDrillMachine;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

/** Stock HV / EV rig out-produces every reactor on one oil field. Field yields and wear: pack bedrock fluid data. */
@Mixin(FluidDrillMachine.class)
public class FluidDrillingRigMixin {

    @ModifyReturnValue(method = "getRigMultiplier", at = @At("RETURN"))
    private static int wfcore$multiplier(int stock, int tier) {
        return switch (tier) {
            case GTValues.HV -> 3;
            case GTValues.EV -> 8;
            default -> stock;
        };
    }

    @ModifyReturnValue(method = "getDepletionChance", at = @At("RETURN"))
    private static int wfcore$wear(int stock, int tier) {
        return tier == GTValues.EV ? 4 : stock;
    }
}
