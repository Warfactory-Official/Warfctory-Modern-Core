package com.norwood.wfcore.mixin;

import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;

import com.norwood.wfcore.pipeline.GtPipeEnd;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PipeBlockEntity.class, remap = false)
public abstract class PipeBlockEntitySpanMixin {

    @Inject(method = "setRemoved", at = @At("TAIL"))
    private void wfcore$unindexSpans(CallbackInfo ci) {
        if ((Object) this instanceof FluidPipeBlockEntity be) GtPipeEnd.unloaded(be);
    }
}
