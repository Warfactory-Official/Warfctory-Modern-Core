package com.norwood.wfcore.power.steam_main;

import com.gregtechceu.gtceu.api.block.PipeBlock;
import com.gregtechceu.gtceu.api.item.PipeBlockItem;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class SteamMainBlockItem extends PipeBlockItem {

    public SteamMainBlockItem(PipeBlock block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("wfcore.power.steam_main.grades").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("wfcore.power.steam_main.throughput",
                (int) SteamMainContent.THROUGHPUT.get()).withStyle(ChatFormatting.AQUA));
    }
}
