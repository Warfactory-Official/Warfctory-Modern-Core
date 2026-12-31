package com.norwood.wfcore.mixin;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import com.norwood.wfcore.power.storage.Cells;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Worn crystals and orbs are no ingredient: a recipe would hand their capacity back. */
@Mixin(Ingredient.class)
public abstract class IngredientWornCrystalMixin {

    @Inject(method = "test(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"), cancellable = true)
    private void wfcore$worn(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && stack != null && Cells.spentIngredient(stack)) cir.setReturnValue(false);
    }
}
