package com.norwood.wfcore.integration.wfweight;

import java.util.List;
import java.util.OptionalDouble;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

import com.wf.wfweight.api.IWeightCompatProvider;
import com.wf.wfweight.v1211.WeightViews1211;

import appeng.api.ids.AEComponents;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.StorageCells;

/** Class-loaded only with AE2. */
final class CellWeights implements IWeightCompatProvider {

    @Override
    public OptionalDouble getUnitWeight(Object raw) {
        int depth = StoredWeights.contentDepth();
        if (!(raw instanceof ItemStack stack) || depth < 0 || !StorageCells.isCellHandled(stack)) {
            return OptionalDouble.empty();
        }
        return StoredWeights.withContents(stack,
                DiskContents.is(stack) ? DiskContents.kilograms(stack, () -> contents(stack, depth)) :
                        contents(stack, depth));
    }

    private static double contents(ItemStack stack, int depth) {
        var cell = StorageCells.getCellInventory(stack, null);
        if (cell == null) {
            return 0;
        }
        double kg = 0;
        for (var entry : cell.getAvailableStacks()) {
            if (entry.getKey() instanceof AEItemKey item) {
                kg += WeightViews1211.stackWeight(item.toStack(), depth) * entry.getLongValue();
            }
        }
        return kg;
    }

    /** wfweight's cache key = components: a disk's hold only its id and item count, a crate's hash ignores its items. */
    @Override
    public boolean cacheable(Object raw) {
        if (!(raw instanceof ItemStack stack)) {
            return true;
        }
        if (DiskContents.is(stack)) {
            return false;
        }
        for (GenericStack held : stack.getOrDefault(AEComponents.STORAGE_CELL_INV, List.<GenericStack>of())) {
            if (held.what() instanceof AEItemKey item && item.get(DataComponents.CONTAINER) != null) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int getPriority() {
        return StoredWeights.PRIORITY;
    }
}
