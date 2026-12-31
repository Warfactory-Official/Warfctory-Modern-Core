package com.norwood.wfcore.integration.wfweight;

import java.util.OptionalDouble;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.wf.wfweight.api.IWeightCompatProvider;
import com.wf.wfweight.api.WeightCompatRegistry;
import com.wf.wfweight.core.WeightResolutionContext;
import com.wf.wfweight.v1211.WeightViews1211;
import net.neoforged.fml.ModList;

/** Item stores wfweight cannot read: super / quantum chests, AE2 cells, AE2 Things disks. Class-loaded only with wfweight. */
public final class StoredWeights {

    static final int PRIORITY = 120;

    private StoredWeights() {}

    public static void register() {
        WeightCompatRegistry.register(new Chests());
        if (ModList.get().isLoaded("ae2")) {
            WeightCompatRegistry.register(new CellWeights());
        }
    }

    /** Nested depth of the contents, or -1 past the limit. */
    static int contentDepth() {
        int depth = WeightResolutionContext.currentDepth() + 1;
        return depth > WeightViews1211.maxNestedDepth() ? -1 : depth;
    }

    static OptionalDouble withContents(ItemStack store, double contents) {
        return contents > 0 ? OptionalDouble.of(WeightViews1211.configuredWeightOf(store, contentDepth()) + contents) :
                OptionalDouble.empty();
    }

    private static final class Chests implements IWeightCompatProvider {

        @Override
        public OptionalDouble getUnitWeight(Object raw) {
            if (!(raw instanceof ItemStack stack)) {
                return OptionalDouble.empty();
            }
            var content = stack.get(GTDataComponents.LARGE_ITEM_CONTENT);
            int depth = contentDepth();
            if (content == null || content.stored().isEmpty() || depth < 0) {
                return OptionalDouble.empty();
            }
            return withContents(stack,
                    WeightViews1211.stackWeight(content.stored().copyWithCount(1), depth) * content.amount());
        }

        /** A crate's component hash ignores its items. */
        @Override
        public boolean cacheable(Object raw) {
            var content = raw instanceof ItemStack stack ? stack.get(GTDataComponents.LARGE_ITEM_CONTENT) : null;
            return content == null || !content.stored().has(DataComponents.CONTAINER);
        }

        @Override
        public int getPriority() {
            return PRIORITY;
        }
    }
}
