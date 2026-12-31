package com.norwood.wfcore.mixin;

import net.minecraft.world.item.ItemStack;

import com.gregtechceu.gtceu.common.cover.ender.EnderItemLinkCover;
import com.norwood.wfcore.integration.wfweight.WeightGate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Predicate;

/** Weighted items never cross an ender channel. */
@Mixin(value = EnderItemLinkCover.class, remap = false)
public class EnderItemLinkCoverWeightMixin {

    @ModifyArg(
            method = "doTransferItems",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/gregtechceu/gtceu/utils/GTTransferUtils;transferItemsFiltered(Lnet/neoforged/neoforge/items/IItemHandler;Lnet/neoforged/neoforge/items/IItemHandler;Ljava/util/function/Predicate;I)I"),
            index = 2,
            require = 2)
    private Predicate<ItemStack> wfcore$excludeWeighted(Predicate<ItemStack> original) {
        return original.and(stack -> !WeightGate.isWeighted(stack));
    }
}
