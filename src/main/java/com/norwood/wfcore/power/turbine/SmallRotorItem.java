package com.norwood.wfcore.power.turbine;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.RotorProperty;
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

/** Not a {@code TurbineRotorBehaviour}: GregTech's own rotor holders take any of those. */
public final class SmallRotorItem implements IMaterialPartItem, ISubItemHandler {

    static final SmallRotorItem INSTANCE = new SmallRotorItem();

    private SmallRotorItem() {}

    @OnlyIn(Dist.CLIENT)
    static ItemColor color() {
        return IMaterialPartItem.getItemStackColor();
    }

    @Override
    public void fillItemCategory(Item item, CreativeModeTab category, NonNullList<ItemStack> items) {
        TurbineRotors.metals().forEach(metal -> items.add(TurbineRotors.rotor(metal.material(), true)));
    }

    @Override
    public int getPartMaxDurability(ItemStack stack) {
        RotorProperty stats = getPartMaterial(stack).getProperty(PropertyKey.ROTOR);
        return stats == null ? 1 : Math.max(1, (int) (TurbineRotors.SMALL_DURABILITY.get() * Math.pow(stats.getDurability(), 0.65)));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag advanced) {
        IMaterialPartItem.super.appendHoverText(stack, context, tooltip, advanced);
        RotorProperty stats = getPartMaterial(stack).getProperty(PropertyKey.ROTOR);
        if (stats == null) return;
        tooltip.add(Component.translatable("metaitem.tool.tooltip.rotor.efficiency", stats.getEfficiency()));
        tooltip.add(Component.translatable("metaitem.tool.tooltip.rotor.power", stats.getPower()));
    }
}
