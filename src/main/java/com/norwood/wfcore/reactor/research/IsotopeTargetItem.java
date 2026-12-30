package com.norwood.wfcore.reactor.research;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import com.norwood.wfcore.reactor.ReactorFuelItem;
import com.norwood.wfcore.reactor.ReactorFuelState;

import java.util.List;

/** Capsule whose wear is the dose received so far. */
public class IsotopeTargetItem extends ReactorFuelItem {

    public IsotopeTargetItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("wfcore.reactor.research.target.dose",
                "%.1f".formatted(ReactorFuelState.of(stack).burnup() * 100)).withStyle(ChatFormatting.GRAY));
    }
}
