package com.norwood.wfcore.reactor.pile;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import com.norwood.wfcore.reactor.ReactorFuelItem;
import com.norwood.wfcore.reactor.ReactorTuning;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** A pile rod; the tooltip shows what it breeds into. */
public class PileRodItem extends ReactorFuelItem {

    public PileRodItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        ReactorTuning.Fuel fuel = PileContent.TUNING.fuel(stack);
        if (fuel == null) return;
        if (fuel.get(PileContent.LIFE) > 0) {
            super.appendHoverText(stack, context, lines, flag);
            Set<Item> seen = new HashSet<>();
            seen.add(stack.getItem());
            MutableComponent chain = name(stack.getItem()).withStyle(ChatFormatting.WHITE);
            for (ItemStack next = fuel.spentStack(); !next.isEmpty() && seen.add(next.getItem()); ) {
                chain.append(Component.literal(" > ").withStyle(ChatFormatting.DARK_GRAY))
                        .append(name(next.getItem()).withStyle(ChatFormatting.GRAY));
                ReactorTuning.Fuel step = PileContent.TUNING.fuel(next);
                if (step == null) break;
                next = step.spentStack();
            }
            lines.add(chain);
        }
        lines.add(Component.translatable("wfcore.reactor.pile.desc." + id(stack.getItem())).withStyle(ChatFormatting.YELLOW));
    }

    private static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).getPath();
    }

    private static MutableComponent name(Item item) {
        return Component.translatable("wfcore.reactor.pile.rod." + id(item));
    }
}
