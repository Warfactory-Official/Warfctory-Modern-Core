package com.norwood.wfcore.mixin;

import com.gregtechceu.gtceu.api.multiblock.MultiblockWorldSavedData;
import com.gregtechceu.gtceu.api.multiblock.pattern.PatternState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Controller removed between chunk load and its first structure check => null position => server crash. */
@Mixin(value = MultiblockWorldSavedData.class, remap = false)
public abstract class MultiblockUnloadMixin {

    @Inject(method = "removeMapping", at = @At("HEAD"), cancellable = true)
    private void wfcore$neverChecked(PatternState state, CallbackInfo ci) {
        if (state.getControllerPos() == null) ci.cancel();
    }
}
