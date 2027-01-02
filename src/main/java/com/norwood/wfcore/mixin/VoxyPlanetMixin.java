package com.norwood.wfcore.mixin;

import com.norwood.wfcore.client.render.VoxyPlanets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "me.cortex.voxy.client.config.VoxyConfig", remap = false)
public abstract class VoxyPlanetMixin {

    @Inject(method = "isRenderingEnabled", at = @At("HEAD"), cancellable = true)
    private void wfcore$notOnPlanets(CallbackInfoReturnable<Boolean> cir) {
        if (VoxyPlanets.onPlanet()) cir.setReturnValue(false);
    }
}
