package com.norwood.wfcore.mixin;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RepairItemRecipe;

import com.norwood.wfcore.power.storage.ToolBattery;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Merging two tools makes a new stack, deleting both batteries. */
@Mixin(RepairItemRecipe.class)
public abstract class StorageRepairRecipeMixin {

    @Inject(method = "canCombine", at = @At("HEAD"), cancellable = true)
    private static void wfcore$batteries(ItemStack first, ItemStack second, CallbackInfoReturnable<Boolean> cir) {
        if (ToolBattery.installed(first) || ToolBattery.installed(second)) cir.setReturnValue(false);
    }
}
