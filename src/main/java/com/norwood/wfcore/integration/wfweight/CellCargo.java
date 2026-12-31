package com.norwood.wfcore.integration.wfweight;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import appeng.api.storage.StorageCells;

/** Vehicle holds refuse AE2 cells with weighted contents, bare or in a container item. Class-loaded only with AE2. */
public final class CellCargo {

    private CellCargo() {}

    public static boolean refused(ItemStack stack) {
        // Weight first: covers every nested cell, cached.
        return WeightGate.isWeighted(stack) && holdsCell(stack);
    }

    private static boolean holdsCell(ItemStack stack) {
        if (StorageCells.isCellHandled(stack)) {
            return WeightGate.isWeighted(stack);
        }
        for (ItemStack inner : stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
                .nonEmptyItems()) {
            if (holdsCell(inner)) {
                return true;
            }
        }
        return false;
    }
}
