package com.norwood.wfcore.mixin;

import net.minecraft.client.renderer.chunk.VisGraph;
import net.minecraft.core.BlockPos;

import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Masked blocks hide no sections behind them. Sodium fills the same graph; runs on mesh workers. */
@Mixin(VisGraph.class)
public class VisGraphMixin {

    @Inject(method = "setOpaque", at = @At("HEAD"), cancellable = true)
    private void wfcore$seeThroughMasked(BlockPos pos, CallbackInfo ci) {
        if (RenderMaskManager.isModelDisabledRaw(pos)) ci.cancel();
    }
}
