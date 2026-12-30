package com.norwood.wfcore.mixin;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;

import com.gregtechceu.gtceu.api.recipe.ToolHeadReplaceRecipe;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;

import com.norwood.wfcore.power.storage.StorageContent;
import com.norwood.wfcore.power.storage.ToolBattery;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** GT builds the new tool from charge numbers alone. */
@Mixin(value = ToolHeadReplaceRecipe.class, remap = false)
public abstract class StorageToolHeadMixin {

    @Inject(method = "assemble(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;",
            at = @At("RETURN"))
    private void wfcore$battery(CraftingInput input, HolderLookup.Provider registries,
                                CallbackInfoReturnable<ItemStack> cir) {
        ItemStack out = cir.getReturnValue();
        if (out.isEmpty()) return;
        for (ItemStack stack : input.items()) {
            if (!ToolBattery.swappable(stack)) continue;
            out.set(StorageContent.TOOL_BATTERY.get(), stack.get(StorageContent.TOOL_BATTERY.get()));
            out.set(GTDataComponents.ENERGY_CONTENT, stack.get(GTDataComponents.ENERGY_CONTENT));
        }
    }

    /** An old tool that crafting damage breaks would leave the battery the new tool already holds. */
    @Inject(method = "getRemainingItems(Lnet/minecraft/world/item/crafting/CraftingInput;)Lnet/minecraft/core/NonNullList;",
            at = @At("RETURN"))
    private void wfcore$moved(CraftingInput input, CallbackInfoReturnable<NonNullList<ItemStack>> cir) {
        for (int i = 0; i < input.size(); i++) {
            if (ToolBattery.installed(input.getItem(i))) cir.getReturnValue().set(i, ItemStack.EMPTY);
        }
    }
}
