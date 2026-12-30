package com.norwood.wfcore.mixin;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.WireProperties;
import com.gregtechceu.gtceu.common.pipelike.cable.Insulation;

import com.norwood.wfcore.power.cable.CableLoss;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Single source of cable loss: placed cables, tooltips and pylon spans all read through here ({@link CableLoss}). */
@Mixin(value = Insulation.class, remap = false)
public abstract class InsulationLossMixin {

    @Inject(method = "modifyProperties(Lcom/gregtechceu/gtceu/api/data/chemical/material/properties/WireProperties;)Lcom/gregtechceu/gtceu/api/data/chemical/material/properties/WireProperties;",
            at = @At("RETURN"), cancellable = true)
    private void wfcore$cableLoss(WireProperties base, CallbackInfoReturnable<WireProperties> cir) {
        cir.setReturnValue(CableLoss.adjust((Insulation) (Object) this, base, cir.getReturnValue()));
    }
}
