package com.norwood.wfcore.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Debug graphs of every compiled density function, ~1.8 s per world open; no config switch in 0.4.0-alpha.0.124. */
@Pseudo
@Mixin(targets = "com.ishland.c2me.opts.dfc.common.gen.GenDumper", remap = false)
public class C2meGraphDumpMixin {

    @Inject(method = "dumpDot", at = @At("HEAD"), cancellable = true, require = 0)
    private static void wfcore$skipGraphs(CallbackInfo ci) {
        ci.cancel();
    }
}
