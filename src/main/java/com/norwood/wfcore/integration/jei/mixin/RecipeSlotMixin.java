package com.norwood.wfcore.integration.jei.mixin;

import java.util.List;

import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.library.gui.ingredients.RecipeSlot;
import mezz.jei.library.gui.ingredients.RecipeSlotIngredients;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

import com.norwood.wfcore.integration.jei.MuiRecipeSlot;

/** Restores pre-19.51 field names; absent => ModularUI RecipeSlotAccessor fails => RecipeSlot class load crashes. */
@Mixin(value = RecipeSlot.class, remap = false)
public abstract class RecipeSlotMixin implements MuiRecipeSlot {

    private @Nullable List<@Nullable ITypedIngredient<?>> allIngredients;
    private @Nullable List<@Nullable ITypedIngredient<?>> displayIngredients;

    @Shadow
    @Final
    @Mutable
    private RecipeSlotIngredients ingredients;

    @Shadow
    private void onDisplayOverridesChanged() {
        throw new AssertionError();
    }

    @Shadow
    private void invalidateTagKey() {
        throw new AssertionError();
    }

    @Override
    public void wfcore$applyMuiIngredients() {
        ingredients = new RecipeSlotIngredients(allIngredients, displayIngredients, () -> onDisplayOverridesChanged());
        allIngredients = null;
        displayIngredients = null;
        invalidateTagKey();
    }
}
