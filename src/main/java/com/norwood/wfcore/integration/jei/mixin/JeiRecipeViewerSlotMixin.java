package com.norwood.wfcore.integration.jei.mixin;

import mezz.jei.api.recipe.RecipeIngredientRole;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.norwood.wfcore.integration.jei.MuiRecipeSlot;

@Mixin(targets = "brachy.modularui.integration.jei.JeiRecipeViewerSlot", remap = false)
public abstract class JeiRecipeViewerSlotMixin {

    @Inject(method = "replaceSlotIngredients",
            at = @At(value = "INVOKE",
                    target = "Lbrachy/modularui/core/mixins/jei/RecipeSlotAccessor;modularui$setDisplayIngredients(Ljava/util/List;)V",
                    shift = At.Shift.AFTER))
    private void wfcore$apply(@Coerce Object recipeSlot, RecipeIngredientRole role, CallbackInfo ci) {
        ((MuiRecipeSlot) recipeSlot).wfcore$applyMuiIngredients();
    }
}
