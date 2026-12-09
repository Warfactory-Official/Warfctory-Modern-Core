package com.norwood.wfcore.powerline;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** One metre of {@link ACConductor} per item. */
public class ACConductorItem extends Item {

    public final ACConductor tier;

    public ACConductorItem(Properties properties, ACConductor tier) {
        super(properties);
        this.tier = tier;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("wfcore.powerline.tooltip.ac_conductor", tier.tier(), tier.throughput));
        tooltip.add(Component.translatable("wfcore.powerline.tooltip.strength", (int) tier.strength()));
    }
}
