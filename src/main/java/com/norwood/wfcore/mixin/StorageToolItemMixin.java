package com.norwood.wfcore.mixin;

import net.minecraft.world.item.ItemStack;

import com.gregtechceu.gtceu.api.item.IGTTool;
import com.gregtechceu.gtceu.api.item.tool.GTToolItem;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.config.ConfigHolder;

import com.norwood.wfcore.power.storage.StorageContent;
import com.norwood.wfcore.power.storage.ToolBattery;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = GTToolItem.class, remap = false)
public abstract class StorageToolItemMixin {

    /** Wear rewrites the battery component mid mining. */
    @Inject(method = "shouldCauseBlockBreakReset", at = @At("HEAD"), cancellable = true)
    private void wfcore$mining(ItemStack oldStack, ItemStack newStack, CallbackInfoReturnable<Boolean> cir) {
        if (!ToolBattery.swappable(oldStack) || !ToolBattery.swappable(newStack)) return;
        ItemStack before = oldStack.copy();
        ItemStack after = newStack.copy();
        before.remove(StorageContent.TOOL_BATTERY.get());
        after.remove(StorageContent.TOOL_BATTERY.get());
        cir.setReturnValue(((IGTTool) this).definition$shouldCauseBlockBreakReset(before, after));
    }

    /** A tool broken by crafting leaves its battery instead of the power unit. */
    @Inject(method = "getCraftingRemainingItem", at = @At("RETURN"), cancellable = true)
    private void wfcore$battery(ItemStack stack, CallbackInfoReturnable<ItemStack> cir) {
        if (!ToolBattery.installed(stack) || cir.getReturnValue().is(stack.getItem())) return;
        ItemStack tool = stack.copy();
        long cost = (long) ((IGTTool) this).getToolStats().getToolDamagePerCraft(tool) *
                ConfigHolder.INSTANCE.machines.energyUsageMultiplier;
        var content = tool.get(GTDataComponents.ENERGY_CONTENT);
        tool.set(GTDataComponents.ENERGY_CONTENT, content.withCharge(Math.max(0, content.charge() - cost)));
        cir.setReturnValue(ToolBattery.remove(tool));
    }
}
