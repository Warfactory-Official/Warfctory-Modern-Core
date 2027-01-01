package com.norwood.wfcore.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import com.gregtechceu.gtceu.common.machine.multiblock.primitive.CharcoalPileIgniterMachine;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.norwood.wfcore.wood.CharcoalBlocks;
import com.norwood.wfcore.wood.WoodTier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = CharcoalPileIgniterMachine.class, remap = false)
public class CharcoalPileTierMixin {

    @WrapOperation(method = "convertLogBlocks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean wfcore$charByDensity(Level level, BlockPos pos, BlockState charcoal, Operation<Boolean> set) {
        WoodTier tier = WoodTier.of(level.getBlockState(pos)::is);
        return set.call(level, pos, CharcoalBlocks.of(tier, charcoal));
    }
}
