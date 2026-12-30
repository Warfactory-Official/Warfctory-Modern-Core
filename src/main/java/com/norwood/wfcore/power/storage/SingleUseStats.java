package com.norwood.wfcore.power.storage;

import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import com.gregtechceu.gtceu.api.item.component.ElectricStats;

import java.util.List;

/** A battery that ships full and only discharges. */
public class SingleUseStats extends ElectricStats {

    public SingleUseStats(long maxCharge, int tier) {
        super(maxCharge, tier, false, true);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("wfcore.power.storage.single_use").withStyle(ChatFormatting.GOLD));
    }

    /** One entry: the default stack is already the full one, and a tab refuses duplicates. */
    @Override
    public void fillItemCategory(Item item, CreativeModeTab category, NonNullList<ItemStack> items) {
        items.add(new ItemStack(item));
    }
}
