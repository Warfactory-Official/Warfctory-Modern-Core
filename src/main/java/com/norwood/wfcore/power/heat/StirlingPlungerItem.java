package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.item.component.IMaterialPartItem;
import com.gregtechceu.gtceu.api.item.component.ISubItemHandler;

import net.minecraft.client.color.item.ItemColor;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;

/** The two hot ends of a Stirling engine in one metal; item damage = seconds run. */
public final class StirlingPlungerItem implements IMaterialPartItem, ISubItemHandler {

    static final StirlingPlungerItem INSTANCE = new StirlingPlungerItem();

    private StirlingPlungerItem() {}

    @OnlyIn(Dist.CLIENT)
    static ItemColor color() {
        return IMaterialPartItem.getItemStackColor();
    }

    @Override
    public void fillItemCategory(Item item, CreativeModeTab category, NonNullList<ItemStack> items) {
        StirlingContent.metals().forEach(metal -> items.add(StirlingContent.plunger(metal.material())));
    }

    @Override
    public int getPartMaxDurability(ItemStack stack) {
        StirlingContent.Metal metal = StirlingContent.metal(stack);
        return metal == null ? 1 : Math.max(1, (int) (metal.hours() * 3_600));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag advanced) {
        IMaterialPartItem.super.appendHoverText(stack, context, tooltip, advanced);
        StirlingContent.Metal metal = StirlingContent.metal(stack);
        if (metal == null) return;
        tooltip.add(Component.translatable("wfcore.power.stirling.plunger.heat", Math.round(metal.heat()), Math.round(StirlingContent.DERATING.get())));
        tooltip.add(Component.translatable("wfcore.power.stirling.plunger.life", Math.round(metal.hours())));
    }
}
