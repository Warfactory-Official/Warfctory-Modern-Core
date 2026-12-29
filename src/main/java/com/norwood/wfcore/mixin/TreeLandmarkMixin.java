package com.norwood.wfcore.mixin;

import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;

import com.norwood.wfcore.common.worldgen.landmark.SiteLandmarks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TreeFeature.class)
public abstract class TreeLandmarkMixin {

    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void wfcore$keepLandmarksBare(FeaturePlaceContext<TreeConfiguration> ctx,
                                          CallbackInfoReturnable<Boolean> cir) {
        if (ctx.level() instanceof WorldGenRegion && SiteLandmarks.refusesTree(ctx.level(), ctx.origin())) {
            cir.setReturnValue(false);
        }
    }
}
