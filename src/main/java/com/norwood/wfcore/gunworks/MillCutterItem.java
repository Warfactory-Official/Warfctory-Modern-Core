package com.norwood.wfcore.gunworks;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Durability = parts it cuts. */
public class MillCutterItem extends Item {

    /** Best quality it reaches, 0 .. 1. */
    public final float limit;

    public MillCutterItem(Properties properties, float limit) {
        super(properties);
        this.limit = limit;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("wfcore.cutter.limit", Math.round(limit * 100)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("wfcore.cutter.left", stack.getMaxDamage() - stack.getDamageValue()).withStyle(ChatFormatting.GRAY));
    }
}
