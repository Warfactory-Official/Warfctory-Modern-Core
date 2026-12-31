package com.norwood.wfcore.power.storage;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import com.norwood.wfcore.WFCore;
import net.minecraft.world.item.ItemStack;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.item.capability.ElectricItem;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;

/** Size and wear of one electric item. A battery both charges and discharges externally; tools are not batteries. */
public final class Cells {

    private static final TagKey<Item> UNWORN_INGREDIENT = TagKey.create(Registries.ITEM, WFCore.id("unworn_ingredient"));

    private Cells() {}

    public static BatteryWear wear(ItemStack stack) {
        return stack.getOrDefault(StorageContent.WEAR.get(), BatteryWear.NONE);
    }

    public static boolean dead(ItemStack stack) {
        return wear(stack).dead();
    }

    /** Too worn for any recipe that asks for it by ingredient; refurbishing does not. */
    public static boolean spentIngredient(ItemStack stack) {
        BatteryWear wear = stack.get(StorageContent.WEAR.get());
        return wear != null && (wear.wear() > 0 || wear.refurbs() > 0) && stack.is(UNWORN_INGREDIENT);
    }

    /** Capacity of an unworn item whose stats say {@code raw}. */
    public static long nominal(ItemStack stack, long raw, int tier, boolean battery) {
        if (!battery) return raw;
        long ticks = (long) StorageTuning.BATTERY_MAX_TICKS.get();
        long capped = Math.min(raw, GTValues.V[tier] * ticks);
        return (long) (capped * StorageTuning.capacityFactor(stack));
    }

    /** At least 1: GT divides by it. A dead battery takes and holds nothing all the same. */
    public static long maxCharge(ItemStack stack, long raw, int tier, boolean battery) {
        long nominal = nominal(stack, raw, tier, battery);
        BatteryWear wear = stack.get(StorageContent.WEAR.get());
        return wear == null ? nominal : Math.max(1, StorageTuning.usable(nominal, wear));
    }

    public static boolean refurbishable(ItemStack stack) {
        BatteryWear wear = stack.get(StorageContent.WEAR.get());
        return wear != null && wear.wear() > 0 && GTCapabilityHelper.getElectricItem(stack) instanceof ElectricItem;
    }

    /** Removes the wear of the battery in {@code stack}, at the cost of its ceiling. */
    public static void refurbish(ItemStack stack) {
        BatteryWear worn = wear(stack);
        ElectricItem item = (ElectricItem) GTCapabilityHelper.getElectricItem(stack);
        long charge = item.getCharge();
        stack.set(StorageContent.WEAR.get(), worn.refurbished());
        item.setCharge(Math.min(charge, item.getMaxCharge()));
    }
}
