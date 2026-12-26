package com.norwood.wfcore.rack;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public class RackCardItem extends Item {

    public final RackCard card;

    public RackCardItem(Properties properties, RackCard card) {
        super(properties);
        this.card = card;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.addAll(stats(card));
    }

    static List<Component> stats(RackCard card) {
        List<Component> tooltip = new ArrayList<>();
        line(tooltip, "compute", card.compute(), ChatFormatting.AQUA);
        line(tooltip, "memory", card.memory(), ChatFormatting.LIGHT_PURPLE);
        line(tooltip, "cooling", card.cooling(), ChatFormatting.BLUE);
        line(tooltip, "heat", card.heat(), ChatFormatting.GOLD);
        line(tooltip, "power", card.power(), ChatFormatting.RED);
        return tooltip;
    }

    private static void line(List<Component> tooltip, String key, int value, ChatFormatting colour) {
        if (value > 0) {
            tooltip.add(Component.translatable("wfcore.rack.card." + key, value).withStyle(colour));
        }
    }
}
