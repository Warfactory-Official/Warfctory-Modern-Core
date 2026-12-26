package com.norwood.wfcore.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Render mask under Sodium: faces towards masked blocks. Runs on mesh workers. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockOcclusionCache", remap = false)
public class SodiumBlockOcclusionMixin {

    @Inject(method = "shouldDrawSide", at = @At("HEAD"), cancellable = true)
    private void wfcore$showFaceTowardMasked(BlockState state, BlockGetter level, BlockPos pos, Direction face,
                                             CallbackInfoReturnable<Boolean> cir) {
        if (RenderMaskManager.isModelDisabledRaw(pos.relative(face))) {
            cir.setReturnValue(true);
        }
    }
}
