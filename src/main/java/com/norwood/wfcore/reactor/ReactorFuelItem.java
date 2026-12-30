package com.norwood.wfcore.reactor;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Fuel that wears in place; the bar shows what is left. */
public class ReactorFuelItem extends Item {

    public ReactorFuelItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return ReactorFuelState.of(stack).burnup() > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Mth.clamp((int) Math.round(13 * (1 - ReactorFuelState.of(stack).burnup())), 0, 13);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x7CDB4A;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("wfcore.reactor.fuel.burnup",
                "%.1f".formatted(ReactorFuelState.of(stack).burnup() * 100)).withStyle(ChatFormatting.GRAY));
    }
}
