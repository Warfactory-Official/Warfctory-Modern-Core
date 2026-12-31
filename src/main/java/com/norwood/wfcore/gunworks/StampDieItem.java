package com.norwood.wfcore.gunworks;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import com.norwood.wfcore.common.data.WFDataComponents;
import com.norwood.wfcore.common.data.WFItems;

import org.jetbrains.annotations.Nullable;

/** Shape = a {@link PowderShape}, or what {@link PartQuality#setup} calls a gun family. */
public class StampDieItem extends Item {

    public StampDieItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(ResourceLocation shape) {
        ItemStack die = WFItems.STAMPING_DIE.asStack();
        die.set(WFDataComponents.DIE_SHAPE.get(), shape);
        return die;
    }

    /** Null = blank. */
    @Nullable
    public static ResourceLocation shape(ItemStack die) {
        return die.get(WFDataComponents.DIE_SHAPE.get());
    }

    public static Component nameOf(ResourceLocation shape) {
        PowderShape powder = PowderShape.of(shape);
        return powder == null ? MillMachine.nameOf(shape.toString()) : powder.title();
    }

    @Override
    public Component getName(ItemStack stack) {
        ResourceLocation shape = shape(stack);
        return shape == null ? super.getName(stack) : Component.translatable("wfcore.die.named", nameOf(shape));
    }
}
