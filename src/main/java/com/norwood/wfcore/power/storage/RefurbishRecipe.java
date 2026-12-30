package com.norwood.wfcore.power.storage;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** A worn or dead battery plus a refurbishment kit. */
public class RefurbishRecipe extends CustomRecipe {

    public RefurbishRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !battery(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack out = battery(input).copyWithCount(1);
        if (!out.isEmpty()) Cells.refurbish(out);
        return out;
    }

    private static ItemStack battery(CraftingInput input) {
        ItemStack battery = ItemStack.EMPTY;
        boolean kit = false;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (!kit && stack.is(StorageContent.KIT.get())) {
                kit = true;
            } else if (battery.isEmpty() && Cells.refurbishable(stack)) {
                battery = stack;
            } else {
                return ItemStack.EMPTY;
            }
        }
        return kit ? battery : ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return StorageContent.REFURBISH.get();
    }
}
