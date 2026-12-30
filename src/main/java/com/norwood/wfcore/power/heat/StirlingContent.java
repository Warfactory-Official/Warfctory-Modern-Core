package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.item.ComponentItem;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.tterrag.registrate.util.entry.ItemEntry;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** The Stirling engine and its plungers: the first generator, meant to be outgrown at LV. */
public final class StirlingContent {

    public static final ReactorTuning TUNING = ReactorTuning.create("stirling");
    static final ReactorTuning.Setting HEAT = TUNING.setting("heat_per_bar", 6);
    static final ReactorTuning.Setting QUALITY = TUNING.setting("share_of_ideal_efficiency", 0.5);
    static final ReactorTuning.Setting STALL = TUNING.setting("celsius_difference_that_stalls", 250);
    static final ReactorTuning.Setting FULL = TUNING.setting("celsius_difference_for_full_speed", 400);
    static final ReactorTuning.Setting INERTIA = TUNING.setting("speed_change_share_per_tick", 0.02);
    static final ReactorTuning.Setting WARMING = TUNING.setting("warming_ticks", 200);
    static final ReactorTuning.Setting DERATING = TUNING.setting("plunger_celsius_lost_per_bar", 20);
    static final ReactorTuning.Setting FILLING = TUNING.setting("bar_filled_per_tick", 0.02);
    static final ReactorTuning.Setting BURST_SECONDS = TUNING.setting("seconds_over_the_limit_until_burst", 30);
    static final ReactorTuning.Setting BURST_RUSH = TUNING.setting("celsius_over_the_limit_that_double_the_strain", 50);
    static final ReactorTuning.Setting BLAST = TUNING.setting("burst_blast_power", 2);

    /** Plunger metals, each keyed by its plate. */
    public static final ReactorTuning PLUNGERS = ReactorTuning.create("stirling_plungers");
    private static final ReactorTuning.Column HEAT_LIMIT = PLUNGERS.column("heat_limit", 600);
    private static final ReactorTuning.Column HOURS = PLUNGERS.column("hours", 10);

    private static final Map<String, Supplier<Material>> CRAFTED = new LinkedHashMap<>();
    /** In the same order on both sides. */
    private static List<Metal> known = List.of();

    public static MachineEntry<MultiblockMachineDefinition> STIRLING;
    static ItemEntry<ComponentItem> PLUNGER;
    static ItemEntry<Item> GEAR;

    static {
        metal("bronze", () -> GTMaterials.Bronze.get(), 800, 10);
        metal("steel", () -> GTMaterials.Steel.get(), 1_050, 20);
    }

    private StirlingContent() {}

    /** @param index from 1 */
    public record Metal(int index, Material material, ReactorTuning.Fuel row) {

        /** Degrees Celsius it holds at 1 bar. */
        public double heat() {
            return row.get(HEAT_LIMIT);
        }

        /** Of running before it is worn out. */
        public double hours() {
            return row.get(HOURS);
        }
    }

    private static void metal(String name, Supplier<Material> material, double heat, double hours) {
        CRAFTED.put(name, material);
        PLUNGERS.addFuel(ResourceLocation.fromNamespaceAndPath("gtceu", name + "_plate")).with(HEAT_LIMIT, heat).with(HOURS, hours);
    }

    static List<Metal> metals() {
        return known;
    }

    /** By {@link Metal#index}; null for 0. */
    @Nullable
    static Metal metal(int index) {
        return index <= 0 || index > known.size() ? null : known.get(index - 1);
    }

    @Nullable
    static Metal metal(ItemStack stack) {
        if (!stack.is(PLUNGER.get())) return null;
        Material material = StirlingPlungerItem.INSTANCE.getPartMaterial(stack);
        for (Metal metal : known) {
            if (metal.material == material) return metal;
        }
        return null;
    }

    public static ItemStack plunger(Material material) {
        ItemStack stack = PLUNGER.asStack();
        StirlingPlungerItem.INSTANCE.setPartMaterial(stack, material);
        return stack;
    }

    static void init() {
        GEAR = ReactorContent.item("heat_flywheel_gear", "Flywheel", Item::new);
        PLUNGER = WF_MACHINES.item("stirling_plunger", ComponentItem::new)
                .lang("%s Stirling Plungers")
                .properties(p -> p.stacksTo(1))
                .model((ctx, prov) -> {})
                .color(() -> StirlingPlungerItem::color)
                .onRegister(GTItems.attach(StirlingPlungerItem.INSTANCE))
                .register();
        STIRLING = HeatContent.machine("heat_stirling", "Small Stirling Engine", StirlingMachine::new, StirlingMachine.SLICES,
                GTBlocks.CASING_BRONZE_BRICKS, HeatContent.solid("machine_casing_bronze_plated_bricks"), "heat_stirling",
                pattern -> pattern
                        .where('C', blocks(GTBlocks.CASING_BRONZE_BRICKS.get())
                                .or(abilities(PartAbility.OUTPUT_ENERGY).setMaxGlobalLimited(2, 1)))
                        .where('H', blocks(GTBlocks.CASING_BRONZE_BRICKS.get()))
                        .where('A', air()),
                HeatContent.tip("stirling.tooltip0"), HeatContent.tip("stirling.tooltip1"), HeatContent.tip("stirling.tooltip2"));
    }

    /** After the scripts' numbers are in. */
    public static void commonSetup() {
        List<Metal> next = new ArrayList<>();
        for (ReactorTuning.Fuel row : PLUNGERS.fuels()) {
            next.add(new Metal(next.size() + 1, ChemicalHelper.getMaterialEntry(BuiltInRegistries.ITEM.get(row.item)).material(), row));
        }
        known = List.copyOf(next);
    }

    static void addRecipes(RecipeOutput provider) {
        MaterialEntry bronze = new MaterialEntry(TagPrefix.plate, GTMaterials.Bronze), rod = new MaterialEntry(TagPrefix.rod, GTMaterials.Iron);
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("power/heat/flywheel_gear"), GEAR.asStack(),
                "RPR", "PwP", "RPR", 'P', bronze, 'R', rod);
        HeatContent.shaped(provider, "stirling", STIRLING, "PGP", "RCR", "PGP",
                'P', bronze, 'G', GEAR.asStack(), 'R', rod, 'C', GTBlocks.CASING_BRONZE_BRICKS.asStack());
        CRAFTED.forEach((name, material) -> VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("power/heat/plunger_" + name), plunger(material.get()),
                "PhP", "PRP", "GfG", 'P', new MaterialEntry(TagPrefix.plate, material.get()), 'R', new MaterialEntry(TagPrefix.rod, material.get()), 'G', Items.GLASS));
    }
}
