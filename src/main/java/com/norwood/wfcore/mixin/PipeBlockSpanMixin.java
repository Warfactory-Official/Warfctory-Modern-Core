package com.norwood.wfcore.mixin;

import com.gregtechceu.gtceu.api.block.PipeBlock;
import com.gregtechceu.gtceu.api.cover.CoverBehavior;
import com.gregtechceu.gtceu.api.pipenet.IPipeNode;
import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import com.norwood.wfcore.pipeline.GtPipeEnd;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PipeBlock.class, remap = false)
public abstract class PipeBlockSpanMixin {

    /** Run face: connectable without a neighbour block (GT closes faces onto air). */
    @Inject(method = "canConnect", at = @At("HEAD"), cancellable = true)
    private void wfcore$runFaceConnects(IPipeNode<?, ?> self, Direction facing, CallbackInfoReturnable<Boolean> cir) {
        if (!(self instanceof FluidPipeBlockEntity be)) return;
        GtPipeEnd end = GtPipeEnd.at(be);
        if (end == null || !end.hasRun(facing)) return;
        CoverBehavior cover = self.getCoverContainer().getCoverAtSide(facing);
        cir.setReturnValue(cover == null || cover.canPipePassThrough());
    }

    @Inject(method = "onRemove", at = @At("HEAD"))
    private void wfcore$dropSpans(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved,
                                  CallbackInfo ci) {
        GtPipeEnd.removed(state, level, pos, next);
    }
}
