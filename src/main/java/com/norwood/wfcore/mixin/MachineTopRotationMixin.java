package com.norwood.wfcore.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.block.property.GTBlockStateProperties;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

/** GregTech turns the front alone. */
@Mixin(MetaMachineBlock.class)
public class MachineTopRotationMixin {

    @ModifyReturnValue(method = "rotate(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/Rotation;)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"))
    private BlockState wfcore$turnTop(BlockState turned, BlockState state, Rotation turn) {
        if (!state.hasProperty(GTBlockStateProperties.UPWARDS_FACING)) {
            return turned;
        }
        Direction top = state.getValue(GTBlockStateProperties.UPWARDS_FACING);
        return turned.setValue(GTBlockStateProperties.UPWARDS_FACING, turn.rotate(top));
    }
}
