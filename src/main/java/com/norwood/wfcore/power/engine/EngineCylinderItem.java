package com.norwood.wfcore.power.engine;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.item.IComponentItem;
import com.gregtechceu.gtceu.api.item.component.IItemComponent;
import com.gregtechceu.gtceu.api.item.component.IMaterialPartItem;
import com.gregtechceu.gtceu.api.item.component.ISubItemHandler;

import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A liner, piston and rings of one material; item damage is its wear. */
public class EngineCylinderItem implements IMaterialPartItem, ISubItemHandler {

    public static ItemStack of(Item item, Material material) {
        ItemStack stack = new ItemStack(item);
        behaviour(stack).setPartMaterial(stack, material);
        return stack;
    }

    @Nullable
    public static EngineCylinderItem behaviour(ItemStack stack) {
        if (stack.getItem() instanceof IComponentItem item) {
            for (IItemComponent component : item.getComponents()) {
                if (component instanceof EngineCylinderItem cylinder) return cylinder;
            }
        }
        return null;
    }

    /** The limits of what {@code stack} is made of, or null when it is no usable cylinder set. */
    @Nullable
    public static EngineContent.Limits limits(ItemStack stack) {
        EngineCylinderItem cylinder = behaviour(stack);
        return cylinder == null ? null : EngineContent.materials.get(cylinder.getPartMaterial(stack));
    }

    /** Number of the texture of {@code stack} in the item model, 0 = the plain one. */
    public static int texture(ItemStack stack) {
        return EngineContent.texture(behaviour(stack).getPartMaterial(stack));
    }

    static int color(ItemStack stack, int layer) {
        return texture(stack) > 0 ? -1 : behaviour(stack).getPartMaterial(stack).getMaterialARGB();
    }

    @Override
    public void fillItemCategory(Item item, CreativeModeTab category, NonNullList<ItemStack> items) {
        EngineContent.materials.keySet().forEach(material -> items.add(of(item, material)));
    }

    @Override
    public int getPartMaxDurability(ItemStack stack) {
        var limits = EngineContent.materials.get(getPartMaterial(stack));
        return limits == null ? 1 : (int) limits.life();
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
                                TooltipFlag isAdvanced) {
        IMaterialPartItem.super.appendHoverText(stack, context, tooltip, isAdvanced);
        var limits = limits(stack);
        if (limits != null) {
            tooltip.add(Component.translatable("wfcore.power.engine.cylinder.heat", (int) limits.heat()));
            tooltip.add(Component.translatable("wfcore.power.engine.cylinder.pressure", (int) limits.pressure()));
            tooltip.addAll(limits.traits());
        }
    }
}
