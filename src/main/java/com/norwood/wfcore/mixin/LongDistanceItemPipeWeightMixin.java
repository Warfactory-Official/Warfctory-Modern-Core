package com.norwood.wfcore.mixin;

import java.util.function.ToIntFunction;

import net.minecraft.world.item.ItemStack;

import com.norwood.wfcore.integration.wfweight.WeightGate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.gregtechceu.gtceu.common.pipelike.item.longdistance.LDItemEndpointMachine$ItemHandlerWrapper", remap = false)
public class LongDistanceItemPipeWeightMixin {

    @Inject(method = "insertItem", at = @At("HEAD"), cancellable = true)
    private void wfcore$blockWeightedInsert(int slot, ItemStack stack, boolean simulate,
                                            CallbackInfoReturnable<ItemStack> cir) {
        if (WeightGate.isWeighted(stack)) {
            cir.setReturnValue(stack);
        }
    }

    @Inject(method = "insertItemBundle", at = @At("HEAD"), cancellable = true)
    private void wfcore$blockWeightedBundle(ItemStack stack, boolean simulate, CallbackInfoReturnable<ItemStack> cir) {
        if (WeightGate.isWeighted(stack)) {
            cir.setReturnValue(stack);
        }
    }

    @Inject(method = "setStackInSlot", at = @At("HEAD"), cancellable = true)
    private void wfcore$blockWeightedSet(int slot, ItemStack stack, CallbackInfo ci) {
        if (WeightGate.isWeighted(stack)) {
            ci.cancel();
        }
    }

    @ModifyVariable(method = "stockInventoryItems", at = @At("HEAD"), argsOnly = true)
    private ToIntFunction<ItemStack> wfcore$excludeWeighted(ToIntFunction<ItemStack> wanted) {
        return stack -> WeightGate.isWeighted(stack) ? 0 : wanted.applyAsInt(stack);
    }
}
