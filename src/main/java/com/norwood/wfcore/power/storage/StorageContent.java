package com.norwood.wfcore.power.storage;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.item.ComponentItem;
import com.gregtechceu.gtceu.api.item.component.ElectricStats;
import com.gregtechceu.gtceu.api.item.datacomponents.SimpleEnergyContent;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;

import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.entry.RegistryEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;

import java.util.function.UnaryOperator;

/** Registrations of storage wear. */
public final class StorageContent {

    public static RegistryEntry<DataComponentType<?>, DataComponentType<BatteryWear>> WEAR;
    public static RegistryEntry<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<RefurbishRecipe>> REFURBISH;
    public static RegistryEntry<DataComponentType<?>, DataComponentType<ItemContainerContents>> TOOL_BATTERY;
    public static ItemEntry<RefurbishKitItem> KIT;
    public static ItemEntry<ComponentItem> LEAD_ACID_LV;
    public static ItemEntry<ComponentItem> LEAD_ACID_MV;
    public static ItemEntry<ComponentItem> SINGLE_USE_LV;
    public static ItemEntry<ComponentItem> SINGLE_USE_MV;

    private StorageContent() {}

    public static void init() {
        StorageTuning.init();
        WEAR = WFCore.WF_MACHINES.simple("battery_wear", Registries.DATA_COMPONENT_TYPE,
                () -> DataComponentType.<BatteryWear>builder().persistent(BatteryWear.CODEC)
                        .networkSynchronized(BatteryWear.STREAM_CODEC).build());
        TOOL_BATTERY = WFCore.WF_MACHINES.simple("tool_battery", Registries.DATA_COMPONENT_TYPE,
                () -> DataComponentType.<ItemContainerContents>builder().persistent(ItemContainerContents.CODEC)
                        .networkSynchronized(ItemContainerContents.STREAM_CODEC).build());
        REFURBISH = WFCore.WF_MACHINES.simple("refurbish_battery", Registries.RECIPE_SERIALIZER,
                () -> new SimpleCraftingRecipeSerializer<>(RefurbishRecipe::new));
        KIT = ReactorContent.item("battery_refurbish_kit", "Battery Refurbishment Kit", RefurbishKitItem::new);
        LEAD_ACID_LV = leadAcid("lv_lead_acid_battery", "Small Lead-Acid Battery", 50_000, GTValues.LV);
        LEAD_ACID_MV = leadAcid("mv_lead_acid_battery", "Medium Lead-Acid Battery", 200_000, GTValues.MV);
        SINGLE_USE_LV = singleUse("lv_single_use_battery", "Small Single-Use Battery", 60_000, GTValues.LV);
        SINGLE_USE_MV = singleUse("mv_single_use_battery", "Medium Single-Use Battery", 240_000, GTValues.MV);
        NeoForge.EVENT_BUS.addListener(StorageTooltip::onTooltip);
        NeoForge.EVENT_BUS.addListener(ToolBattery::onStackedOn);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ToolBattery::onDestroy);
        NeoForge.EVENT_BUS.addListener(ToolBattery::onGrindstone);
    }

    private static ItemEntry<ComponentItem> leadAcid(String id, String lang, long capacity, int tier) {
        return battery(id, lang, ElectricStats.createRechargeableBattery(capacity, tier), properties -> properties);
    }

    private static ItemEntry<ComponentItem> singleUse(String id, String lang, long capacity, int tier) {
        return battery(id, lang, new SingleUseStats(capacity, tier), properties -> properties
                .component(GTDataComponents.ENERGY_CONTENT, new SimpleEnergyContent(capacity, capacity)));
    }

    private static ItemEntry<ComponentItem> battery(String id, String lang, ElectricStats stats,
                                                    UnaryOperator<Item.Properties> properties) {
        return WFCore.WF_MACHINES.item(id, ComponentItem::new)
                .lang(lang)
                .properties(properties::apply)
                .model(NonNullBiConsumer.noop())
                .onRegister(GTItems.modelPredicate(GTCEu.id("battery"), ElectricStats::getStoredPredicate))
                .onRegister(GTItems.attach(stats))
                .register();
    }

    public static void addRecipes(RecipeOutput provider) {
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("power/storage/refurbish_kit"), KIT.asStack(),
                "RPR", "WCW", "RPR",
                'R', new MaterialEntry(TagPrefix.plate, GTMaterials.Rubber),
                'P', new MaterialEntry(TagPrefix.dust, GTMaterials.Redstone),
                'W', new MaterialEntry(TagPrefix.wireGtSingle, GTMaterials.Copper),
                'C', CustomTags.LV_CIRCUITS);
    }
}
