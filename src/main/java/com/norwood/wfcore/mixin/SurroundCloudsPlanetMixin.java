package com.norwood.wfcore.mixin;

import com.norwood.wfcore.client.render.VoxyPlanets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A planet has its own clouds; these stand at a flat world's height, in its hills. */
@Pseudo
@Mixin(targets = "org.orecruncher.dsurround.processing.CloudHandler", remap = false)
public abstract class SurroundCloudsPlanetMixin {

    @Inject(method = "isActive", at = @At("HEAD"), cancellable = true)
    private void wfcore$notOnPlanets(CallbackInfoReturnable<Boolean> cir) {
        if (VoxyPlanets.onPlanet()) cir.setReturnValue(false);
    }
}
