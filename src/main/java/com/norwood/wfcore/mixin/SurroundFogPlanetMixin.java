package com.norwood.wfcore.mixin;

import com.norwood.wfcore.client.render.VoxyPlanets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A planet fades its land into its own air; this one draws a ring at the edge of near land. */
@Pseudo
@Mixin(targets = "org.orecruncher.dsurround.processing.fog.HolisticFogRangeCalculator", remap = false)
public abstract class SurroundFogPlanetMixin {

    @Inject(method = "enabled", at = @At("HEAD"), cancellable = true)
    private void wfcore$notOnPlanets(CallbackInfoReturnable<Boolean> cir) {
        if (VoxyPlanets.onPlanet()) cir.setReturnValue(false);
    }
}
