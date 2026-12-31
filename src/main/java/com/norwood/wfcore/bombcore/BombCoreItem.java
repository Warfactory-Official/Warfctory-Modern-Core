package com.norwood.wfcore.bombcore;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public class BombCoreItem extends Item {

    public BombCoreItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        decay(stack, context, tooltip);
        tooltip.add(Component.translatable("wfcore.bomb.core.tooltip").withStyle(ChatFormatting.GRAY));
    }

    static void decay(ItemStack stack, TooltipContext context, List<Component> tooltip) {
        CoreTraits core = stack.get(BombContent.CORE);
        if (core == null || context.level() == null) {
            return;
        }
        long hours = (core.expires() - context.level().getGameTime()) / 72_000;
        tooltip.add(hours < 0 ? Component.translatable("wfcore.bomb.decayed").withStyle(ChatFormatting.RED)
                : Component.translatable("wfcore.bomb.decays_in", hours / 24, hours % 24).withStyle(ChatFormatting.GOLD));
    }
}
