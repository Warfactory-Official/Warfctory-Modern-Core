package com.norwood.wfcore.mixin;

import net.minecraft.core.BlockPos;

import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Masked blocks hide no entities or machines behind them. Runs on Entity Culling's thread. */
@Pseudo
@Mixin(targets = "dev.tr7zw.entityculling.Provider", remap = false)
public class EntityCullingMaskMixin {

    @Inject(method = "isOpaqueFullCube", at = @At("HEAD"), cancellable = true)
    private void wfcore$seeThroughMasked(int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        if (RenderMaskManager.isModelDisabledRaw(new BlockPos(x, y, z))) cir.setReturnValue(false);
    }
}
