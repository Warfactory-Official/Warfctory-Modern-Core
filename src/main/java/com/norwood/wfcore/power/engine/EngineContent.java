package com.norwood.wfcore.power.engine;

import net.minecraft.ChatFormatting;
import java.util.Locale;
import java.util.ArrayList;
import java.text.DecimalFormatSymbols;
import java.text.DecimalFormat;
import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.item.ComponentItem;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.multiblock.pattern.MultiblockPatternBuilder;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;
import com.tterrag.registrate.util.entry.ItemEntry;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

public final class EngineContent {

    public static final ReactorTuning TUNING = ReactorTuning.create("engine");

    static final ReactorTuning.Setting IDLE_RPM = TUNING.setting("idle_rpm", 300);
    static final ReactorTuning.Setting MAX_RPM = TUNING.setting("max_rpm", 1200);
    static final ReactorTuning.Setting RPM_PER_EU = TUNING.setting("rpm_per_eu_of_stroke_work", 0.3);
    static final ReactorTuning.Setting INERTIA = TUNING.setting("rpm_change_share_per_tick", 0.02);
    static final ReactorTuning.Setting REFERENCE_RPM = TUNING.setting("timing_reference_rpm", 600);
    static final ReactorTuning.Setting ADVANCE = TUNING.setting("ideal_advance_degrees_per_100_rpm", 1);
    static final ReactorTuning.Setting KNOCK_TOLERANCE = TUNING.setting("knock_tolerance_degrees", 3);
    static final ReactorTuning.Setting TIMING_QUIRK = TUNING.setting("best_timing_quirk_degrees", 2.5);
    static final ReactorTuning.Setting LATE_LOSS = TUNING.setting("output_loss_per_degree_late", 0.025);
    static final ReactorTuning.Setting EARLY_LOSS = TUNING.setting("output_loss_per_degree_early", 0.01);
    static final ReactorTuning.Setting WET_HEATING = TUNING.setting("celsius_per_stroke_eu_cooled", 0.12);
    static final ReactorTuning.Setting DRY_HEATING = TUNING.setting("celsius_per_stroke_eu_uncooled", 0.9);
    static final ReactorTuning.Setting THERMAL_RATE = TUNING.setting("temperature_change_share_per_tick", 0.002);
    static final ReactorTuning.Setting DRY_LUBE_WEAR = TUNING.setting("wear_factor_without_lubricant", 40);
    static final ReactorTuning.Setting DRY_COOLANT_WEAR = TUNING.setting("wear_factor_without_coolant", 5);
    static final ReactorTuning.Setting OVERHEAT_WEAR = TUNING.setting("wear_per_celsius_over_limit", 0.1);
    static final ReactorTuning.Setting OVERPRESSURE_WEAR = TUNING.setting("wear_per_pressure_overload", 200);
    static final ReactorTuning.Setting KNOCK_WEAR = TUNING.setting("wear_per_knock", 200);
    static final ReactorTuning.Setting ROUGH_WEAR = TUNING.setting("extra_wear_share_per_lost_cylinder", 0.25);
    static final ReactorTuning.Setting LUBE_RATE = TUNING.setting("lubricant_mb_per_cylinder_per_100_rpm_tick", 0.001);
    static final ReactorTuning.Setting COOLANT_RATE = TUNING.setting("coolant_mb_per_stroke_eu_tick", 0.0005);
    static final ReactorTuning.Setting EFFICIENCY = TUNING.setting("large_engine_efficiency", 1);
    static final ReactorTuning.Setting LARGE_BORE = TUNING.setting("large_engine_displacement_share", 2);
    static final ReactorTuning.Setting SMALL_BORE = TUNING.setting("small_engine_displacement_share", 0.5);
    static final ReactorTuning.Setting SMALL_PRESSURE = TUNING.setting("small_engine_pressure_limit", 900);
    static final ReactorTuning.Setting PORTABLE_EFFICIENCY = TUNING.setting("portable_engine_efficiency", 0.8);
    static final ReactorTuning.Setting WARNING_TEMPERATURE = TUNING.setting("warning_temperature", 600);
    static final ReactorTuning.Setting SEIZE_TEMPERATURE = TUNING.setting("seize_temperature", 800);
    static final ReactorTuning.Setting BLOWOUT_BLAST = TUNING.setting("blowout_blast_power", 1);
    static final ReactorTuning.Setting SEIZE_BLAST = TUNING.setting("seize_blast_power", 3);
    static final ReactorTuning.Setting COLD_LOSS = TUNING.setting("cold_site_output_loss", 0.03);
    static final ReactorTuning.Setting COLD_START = TUNING.setting("cold_start_ticks_per_degree", 4);
    static final ReactorTuning.Setting COLD_KNOCK = TUNING.setting("knock_degrees_later_per_celsius_cold", 0.1);
    static final ReactorTuning.Setting HOT_KNOCK = TUNING.setting("knock_degrees_earlier_per_celsius_hot", 1 / 15.0);
    static final ReactorTuning.Setting HUMID_KNOCK = TUNING.setting("knock_degrees_later_humid", 1);
    static final ReactorTuning.Setting HUMID_LOSS = TUNING.setting("humid_site_output_loss", 0.02);
    static final ReactorTuning.Setting WARM_BLOCK = TUNING.setting("cold_start_below_block_celsius", 60);

    public static final ReactorTuning.Column FUEL_EU = TUNING.column("eu_per_mb", 256);
    public static final ReactorTuning.Column FUEL_TIMING = TUNING.column("ideal_timing", 15);
    static final ReactorTuning.Column FUEL_DIRT = TUNING.column("wear_factor", 1);
    static final ReactorTuning.Column FUEL_KNOCK_MARGIN = TUNING.column("knock_margin_degrees", 0);
    static final ReactorTuning.Column FUEL_COLD_START = TUNING.column("cold_start_factor", 1);

    /** Cylinder materials, each keyed by its plate. */
    public static final ReactorTuning CYLINDERS = ReactorTuning.create("engine_cylinders");
    static final ReactorTuning.Column HEAT_LIMIT = CYLINDERS.column("heat_limit", 400);
    static final ReactorTuning.Column PRESSURE_LIMIT = CYLINDERS.column("pressure_limit", 700);
    static final ReactorTuning.Column LIFE = CYLINDERS.column("life", 288_000);
    static final ReactorTuning.Column AIR_COOLED = CYLINDERS.column("needs_no_coolant", 0);
    static final ReactorTuning.Column SELF_LUBRICATING = CYLINDERS.column("needs_no_lubricant", 0);
    static final ReactorTuning.Column REVS = CYLINDERS.column("revs_factor", 1);
    static final ReactorTuning.Column THRIFT = CYLINDERS.column("fuel_energy_factor", 1);
    static final ReactorTuning.Column KNOCK_SHARE = CYLINDERS.column("knock_wear_factor", 1);
    static final ReactorTuning.Column CLEANLINESS = CYLINDERS.column("dirty_fuel_resistance", 0);
    static final ReactorTuning.Column SHATTER_KNOCK = CYLINDERS.column("shatters_above_knock", 1_000);

    /** What a cylinder material withstands: block temperature, EU per stroke, and wear points it lasts. */
    public record Limits(Material material, ReactorTuning.Fuel row) {

        public double heat() {
            return row.get(HEAT_LIMIT);
        }

        public double pressure() {
            return row.get(PRESSURE_LIMIT);
        }

        public double life() {
            return row.get(LIFE);
        }

        public boolean airCooled() {
            return row.get(AIR_COOLED) != 0;
        }

        public boolean selfLubricating() {
            return row.get(SELF_LUBRICATING) != 0;
        }

        public double revs() {
            return row.get(REVS);
        }

        public double thrift() {
            return row.get(THRIFT);
        }

        public double knockShare() {
            return row.get(KNOCK_SHARE);
        }

        /** Share of a fuel's extra wear it is spared. */
        public double cleanliness() {
            return row.get(CLEANLINESS);
        }

        /** Knock that breaks it at once. */
        public double shatterKnock() {
            return row.get(SHATTER_KNOCK);
        }

        public List<Component> traits() {
            List<Component> out = new ArrayList<>();
            if (airCooled()) out.add(trait("cylinder.air_cooled", true));
            if (selfLubricating()) out.add(trait("cylinder.self_lubricating", true));
            if (cleanliness() > 0) out.add(trait("cylinder.clean", true, percent(cleanliness())));
            if (thrift() != 1) out.add(trait("cylinder.thrift", thrift() > 1, percent(thrift() - 1)));
            if (revs() != 1) out.add(trait("cylinder.revs", revs() > 1, percent(revs() - 1)));
            if (knockShare() != 1) out.add(trait("cylinder.knock", knockShare() < 1, times(knockShare())));
            if (shatterKnock() < SHATTER_KNOCK.fallback()) out.add(trait("cylinder.shatters", false, percent(shatterKnock())));
            return out;
        }
    }

    private static Component trait(String key, boolean good, Object... args) {
        return Component.translatable("wfcore.power.engine." + key, args).withStyle(good ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    private static String percent(double share) {
        return "%+d%%".formatted(Math.round(share * 100));
    }

    private static String times(double factor) {
        return "x" + new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT)).format(factor);
    }

    /** What sets {@code fuel} apart from diesel. */
    public static List<Component> traits(ReactorTuning.Fuel fuel) {
        List<Component> out = new ArrayList<>();
        double dirt = fuel.get(FUEL_DIRT), margin = fuel.get(FUEL_KNOCK_MARGIN), cold = fuel.get(FUEL_COLD_START);
        if (dirt != 1) out.add(trait("fuel.dirt", dirt < 1, times(dirt)));
        if (margin != 0) out.add(trait(margin > 0 ? "fuel.knock_proof" : "fuel.knocks", margin > 0));
        if (cold != 1) out.add(trait(cold == 0 ? "fuel.starts_cold" : "fuel.cold", cold < 1, times(cold)));
        return out;
    }

    private static final Map<String, Supplier<Material>> CRAFTED = new LinkedHashMap<>();
    static Map<Material, Limits> materials = Map.of();
    /** In the same order on both sides. */
    static List<Limits> known = List.of();

    static {
        material("bronze", () -> GTMaterials.Bronze.get(), 250, 300, 108_000);
        material("steel", () -> GTMaterials.Steel.get(), 400, 700, 288_000);
        material("stainless_steel", () -> GTMaterials.StainlessSteel.get(), 500, 900, 432_000);
        material("titanium", () -> GTMaterials.Titanium.get(), 650, 1_200, 576_000);
        material("tungsten_steel", () -> GTMaterials.TungstenSteel.get(), 900, 1_600, 1_152_000);
        material("aluminium", () -> GTMaterials.Aluminium.get(), 350, 500, 216_000).with(AIR_COOLED, 1);
        material("cobalt_brass", () -> GTMaterials.CobaltBrass.get(), 350, 600, 240_000).with(SELF_LUBRICATING, 1);
        material("invar", () -> GTMaterials.Invar.get(), 400, 600, 240_000).with(THRIFT, 1.15).with(KNOCK_SHARE, 3);
        material("magnalium", () -> GTMaterials.Magnalium.get(), 350, 700, 96_000).with(REVS, 1.3);
        material("ultimet", () -> GTMaterials.Ultimet.get(), 600, 900, 432_000).with(CLEANLINESS, 1);
        material("tungsten_carbide", () -> GTMaterials.TungstenCarbide.get(), 1_000, 1_200, 2_304_000).with(SHATTER_KNOCK, 0.5);

        fuel("diesel", 480, 16);
        fuel("cetane_boosted_diesel", 720, 12).with(FUEL_COLD_START, 0);
        fuel("bio_diesel", 256, 13).with(FUEL_DIRT, 0.8).with(FUEL_COLD_START, 3);
        fuel("light_fuel", 320, 14);
        fuel("naphtha", 320, 22).with(FUEL_KNOCK_MARGIN, -2);
        fuel("gasoline", 1_600, 28).with(FUEL_KNOCK_MARGIN, -2);
        fuel("high_octane_gasoline", 3_200, 34).with(FUEL_KNOCK_MARGIN, 6);
        fuel("ethanol", 192, 24).with(FUEL_KNOCK_MARGIN, 5);
        fuel("methanol", 64, 26).with(FUEL_KNOCK_MARGIN, 5);
        fuel("heavy_fuel", 240, 10).with(FUEL_DIRT, 3).with(FUEL_COLD_START, 4);
        fuel("sulfuric_light_fuel", 240, 14).with(FUEL_DIRT, 3);
    }

    private static final List<String> TEXTURED = List.copyOf(CRAFTED.keySet());

    public static MachineEntry<MultiblockMachineDefinition> ENGINE, SMALL;
    public static MachineEntry<MachineDefinition> PORTABLE_LV, PORTABLE_MV;

    public static ItemEntry<ComponentItem> CYLINDER;

    private EngineContent() {}

    private static ReactorTuning.Fuel material(String name, Supplier<Material> material, double heat, double pressure, double life) {
        CRAFTED.put(name, material);
        return CYLINDERS.addFuel(ResourceLocation.fromNamespaceAndPath("gtceu", name + "_plate")).with(HEAT_LIMIT, heat)
                .with(PRESSURE_LIMIT, pressure).with(LIFE, life);
    }

    private static ReactorTuning.Fuel fuel(String fluid, double eu, double timing) {
        return TUNING.addFuel(ResourceLocation.fromNamespaceAndPath("gtceu", fluid + "_bucket")).with(FUEL_EU, eu)
                .with(FUEL_TIMING, timing);
    }

    /** 1-based place of {@code material} among those with a texture of their own, 0 = none. */
    static int texture(Material material) {
        return TEXTURED.indexOf(material.getName()) + 1;
    }

    static void fill(EngineSim.Rules rules) {
        rules.idleRpm = IDLE_RPM.get();
        rules.maxRpm = MAX_RPM.get();
        rules.rpmPerEu = RPM_PER_EU.get();
        rules.inertia = INERTIA.get();
        rules.referenceRpm = REFERENCE_RPM.get();
        rules.advancePer100Rpm = ADVANCE.get();
        rules.knockTolerance = KNOCK_TOLERANCE.get();
        rules.lateLoss = LATE_LOSS.get();
        rules.earlyLoss = EARLY_LOSS.get();
        rules.wetHeating = WET_HEATING.get();
        rules.dryHeating = DRY_HEATING.get();
        rules.thermalRate = THERMAL_RATE.get();
        rules.dryLubeWear = DRY_LUBE_WEAR.get();
        rules.dryCoolantWear = DRY_COOLANT_WEAR.get();
        rules.overheatWear = OVERHEAT_WEAR.get();
        rules.overpressureWear = OVERPRESSURE_WEAR.get();
        rules.knockWear = KNOCK_WEAR.get();
        rules.roughWear = ROUGH_WEAR.get();
        rules.lubeMbPerCylinderRev = LUBE_RATE.get();
        rules.coolantMbPerEu = COOLANT_RATE.get();
    }

    public static void init() {
        CYLINDER = WF_MACHINES.item("engine_cylinder_set", ComponentItem::new)
                .lang("%s Cylinder Set")
                .properties(p -> p.stacksTo(1))
                .model((ctx, prov) -> {})
                .color(() -> () -> EngineCylinderItem::color)
                .onRegister(GTItems.attach(new EngineCylinderItem()))
                .register();

        SMALL = engine("engine_small", "Small Combustion Engine", EngineSize.SMALL);
        ENGINE = engine("engine_large", "Large Combustion Engine", EngineSize.LARGE);

        PORTABLE_LV = portable("engine_portable_lv", "Portable Engine (LV)", GTValues.LV);
        PORTABLE_MV = portable("engine_portable_mv", "Portable Engine (MV)", GTValues.MV);
    }

    private static MachineEntry<MultiblockMachineDefinition> engine(String id, String lang, EngineSize size) {
        return WF_MACHINES.multiblock(id, info -> new EngineMachine(info, size))
                .langValue(lang)
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(size.casing)
                .tooltips(Component.translatable("wfcore.power.engine.tooltip0"),
                        Component.translatable("wfcore.power.engine.tooltip1"),
                        Component.translatable("wfcore.power.engine.tooltip2"),
                        Component.translatable("wfcore.power.engine.tooltip3"),
                        Component.translatable("wfcore.power.engine.tooltip4", EngineSize.LEAST_ROWS * 2, size.cylinders()),
                        Component.translatable("wfcore.power.engine.tooltip5." + (size == EngineSize.SMALL ? "small" : "large")))
                .pattern(definition -> {
                    var pattern = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP,
                            RelativeDirection.RIGHT);
                    pattern.slice(size.front)
                            .sliceRepeatable(EngineSize.LEAST_ROWS + 1, size.rows + 1, size.bay)
                            .slice(size.rear).slice(size.rear);
                    return pattern
                            .where('S', controller(blocks(definition.getBlock())))
                            .where('C', blocks(size.casing.get())
                                    .or(abilities(PartAbility.OUTPUT_ENERGY).setMaxGlobalLimited(4, 1))
                                    .or(abilities(PartAbility.IMPORT_FLUIDS).setMaxGlobalLimited(3, 2))
                                    .or(abilities(PartAbility.IMPORT_ITEMS).setMaxGlobalLimited(1))
                                    .or(abilities(PartAbility.EXPORT_ITEMS).setMaxGlobalLimited(1))
                                    .or(abilities(PartAbility.MAINTENANCE).setExactLimit(1)))
                            .where('E', blocks(size.casing.get()))
                            .where('P', blocks(size.exhaust.get()))
                            .where('A', air())
                            .where(' ', any())
                            .build();
                })
                .workableCasingModel(GTCEu.id("block/casings/solid/machine_casing_" + size.sheet), WFCore.id("block/multiblock/engine_large"))
                .register();
    }

    private static MachineEntry<MachineDefinition> portable(String id, String lang, int tier) {
        return WF_MACHINES.machine(id, info -> new PortableEngineMachine(info, tier))
                .item().model(NonNullBiConsumer.noop()).build()
                .langValue(lang)
                .rotationState(RotationState.NON_Y_AXIS)
                .tier(tier)
                .tooltips(Component.translatable("wfcore.power.engine.portable.tooltip0"),
                        Component.translatable("wfcore.power.engine.portable.tooltip1", GTValues.V[tier]))
                .workableTieredHullModel(WFCore.id("block/multiblock/engine_large"))
                .hasBER(false)
                .register();
    }

    public static void addRecipes(RecipeOutput provider) {
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/engine/controller"), ENGINE.asStack(),
                "PCP", "OHO", "SCS",
                'C', CustomTags.EV_CIRCUITS, 'H', GTMachines.HULL[GTValues.EV].asStack(), 'S', SMALL.asStack(),
                'O', GTItems.ELECTRIC_PISTON_EV.asStack(), 'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Titanium));
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/engine/small_controller"), SMALL.asStack(),
                "PCP", "OHO", "PCP",
                'C', CustomTags.LV_CIRCUITS, 'H', GTMachines.HULL[GTValues.LV].asStack(),
                'O', GTItems.ELECTRIC_PISTON_LV.asStack(), 'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Steel));
        portableRecipe(provider, "lv", PORTABLE_LV, GTValues.LV, CustomTags.LV_CIRCUITS,
                GTItems.ELECTRIC_PISTON_LV.asStack());
        portableRecipe(provider, "mv", PORTABLE_MV, GTValues.MV, CustomTags.MV_CIRCUITS,
                GTItems.ELECTRIC_PISTON_MV.asStack());
        CRAFTED.forEach((name, material) -> VanillaRecipeHelper.addShapedRecipe(provider,
                WFCore.id("reactor/engine/cylinder_" + name), EngineCylinderItem.of(CYLINDER.get(), material.get()),
                "PhP", "PRP", "PfP",
                'P', new MaterialEntry(TagPrefix.plate, material.get()),
                'R', new MaterialEntry(TagPrefix.rod, material.get())));
    }

    private static void portableRecipe(RecipeOutput provider, String key, MachineEntry<MachineDefinition> machine,
                                       int tier, net.minecraft.tags.TagKey<net.minecraft.world.item.Item> circuit,
                                       ItemStack piston) {
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/engine/portable_" + key), machine.asStack(),
                "PCP", "OHO", "PPP",
                'C', circuit, 'H', GTMachines.HULL[tier].asStack(), 'O', piston,
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Steel));
    }

    public static void commonSetup() {
        Map<Material, Limits> next = new LinkedHashMap<>();
        for (ReactorTuning.Fuel row : CYLINDERS.fuels()) {
            Material material = ChemicalHelper.getMaterialEntry(BuiltInRegistries.ITEM.get(row.item)).material();
            next.put(material, new Limits(material, row));
        }
        materials = next;
        known = List.copyOf(next.values());
    }
}
