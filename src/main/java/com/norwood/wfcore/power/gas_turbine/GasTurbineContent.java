package com.norwood.wfcore.power.gas_turbine;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.multiblock.pattern.MultiblockPatternBuilder;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.tterrag.registrate.util.entry.BlockEntry;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** Gas turbine and its recovery boiler. A fuel row is keyed by the fuel's bucket item. */
public final class GasTurbineContent {

    public static final ReactorTuning TUNING = ReactorTuning.create("gas_turbine");

    static final ReactorTuning.Setting AIR = TUNING.setting("compressor_fuel_eu_per_tick", 5_734);
    static final ReactorTuning.Setting POWER = TUNING.setting("rotor_optimum_eu_per_tick", 2_048);
    static final ReactorTuning.Setting EFFICIENCY = TUNING.setting("efficiency", 0.5);
    static final ReactorTuning.Setting EFFICIENCY_PER_POINT = TUNING.setting("efficiency_per_rotor_point", 0.002);
    static final ReactorTuning.Setting IDLE_SHARE = TUNING.setting("idle_fuel_share", 0.05);
    static final ReactorTuning.Setting OVERFEED = TUNING.setting("overfeed_penalty", 0.5);
    static final ReactorTuning.Setting MAX_THROTTLE = TUNING.setting("max_throttle", 120);
    static final ReactorTuning.Setting STARTUP = TUNING.setting("startup_ticks", 580);
    static final ReactorTuning.Setting IGNITION = TUNING.setting("ignition_tick", 50);
    static final ReactorTuning.Setting SPOOL = TUNING.setting("throttle_percent_per_tick", 0.25);
    static final ReactorTuning.Setting RPM_RATE = TUNING.setting("rpm_per_tick", 0.2);
    static final ReactorTuning.Setting TEMP_RATE = TUNING.setting("temperature_per_tick", 1);
    static final ReactorTuning.Setting IDLE_TEMP = TUNING.setting("idle_temperature", 400);
    static final ReactorTuning.Setting RICH_TEMP = TUNING.setting("rich_temperature", 600);
    static final ReactorTuning.Setting LIMIT_BASE = TUNING.setting("rotor_temperature_base", 800);
    static final ReactorTuning.Setting LIMIT_PER_BLAST = TUNING.setting("rotor_temperature_per_blast_kelvin", 0.2);
    static final ReactorTuning.Setting NO_BLAST = TUNING.setting("rotor_default_blast_kelvin", 1_200);
    static final ReactorTuning.Setting STRESS_TICKS = TUNING.setting("ticks_to_failure_100_degrees_over", 600);
    static final ReactorTuning.Setting WARN = TUNING.setting("warning_stress", 0.4);
    static final ReactorTuning.Setting LUBE_TICKS = TUNING.setting("ticks_per_lubricant_mb", 10);
    static final ReactorTuning.Setting WEAR_TICKS = TUNING.setting("ticks_per_rotor_wear", 20);
    static final ReactorTuning.Setting HOT_WEAR = TUNING.setting("rotor_wear_per_tick_100_degrees_over", 2);
    static final ReactorTuning.Setting DRY_WEAR = TUNING.setting("rotor_wear_per_tick_unlubricated", 5);
    static final ReactorTuning.Setting COLD_PER_DEGREE = TUNING.setting("output_per_degree_below_15", 0.004);
    static final ReactorTuning.Setting COLD_MAX = TUNING.setting("climate_max_change", 0.05);
    static final ReactorTuning.Setting HUMID_LOSS = TUNING.setting("humid_site_output_loss", 0.015);
    static final ReactorTuning.Setting HUMID_FLAME = TUNING.setting("humid_site_flame_celsius_less", 15);
    static final ReactorTuning.Setting FROST_START = TUNING.setting("longer_start_share_per_celsius_cold", 0.02);
    static final ReactorTuning.Setting FROST_START_MAX = TUNING.setting("longer_start_share_max", 0.5);
    static final ReactorTuning.Setting EXHAUST = TUNING.setting("exhaust_heat_share", 0.33);
    static final ReactorTuning.Setting SMALL_SHARE = TUNING.setting("small_turbine_share", 0.0625);
    static final ReactorTuning.Setting BURST_POWER = TUNING.setting("failure_explosion_power", 3);

    static final ReactorTuning.Column ENERGY = TUNING.column("energy", 50);
    static final ReactorTuning.Column FLAME = TUNING.column("flame", 1_100);

    public static MachineEntry<MultiblockMachineDefinition> GAS_TURBINE, SMALL;
    public static MachineEntry<MultiblockMachineDefinition> BOILER;
    static BlockEntry<Block> BOILER_CASING;

    private GasTurbineContent() {}

    public static void init() {
        fuel("natural_gas", 50, 1_100);
        fuel("wood_gas", 60, 1_000);
        fuel("sulfuric_gas", 62, 1_100);
        fuel("coal_gas", 240, 1_150);
        fuel("methane", 280, 1_200);
        fuel("ethylene", 320, 1_350);
        fuel("refinery_gas", 400, 1_300);
        fuel("ethane", 420, 1_250);
        fuel("propene", 480, 1_350);
        fuel("propane", 580, 1_300);
        fuel("lpg", 800, 1_300);
        fuel("butene", 640, 1_400);
        fuel("butane", 740, 1_350);
        fuel("phenol", 720, 1_450);
        fuel("benzene", 880, 1_500);
        fuel("nitrobenzene", 3_200, 1_800);

        BOILER_CASING = ReactorContent.casing("gas_turbine_boiler_casing", "Recovery Boiler Casing",
                "gas_turbine_boiler_casing");

        SMALL = turbine("gas_turbine_small", "Small Gas Turbine", GasTurbineSize.SMALL, "solid/machine_casing_solid_steel");
        GAS_TURBINE = turbine("gas_turbine", "Gas Turbine", GasTurbineSize.LARGE, "mechanic/machine_casing_turbine_stainless_steel");

        BOILER = WF_MACHINES.multiblock("gas_turbine_boiler", GasTurbineBoilerMachine::new)
                .langValue("Heat Recovery Boiler")
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(() -> BOILER_CASING.get())
                .tooltips(Component.translatable("wfcore.power.gas_turbine.boiler_tooltip0"),
                        Component.translatable("wfcore.power.gas_turbine.boiler_tooltip1"))
                .pattern(definition -> {
                    var pattern = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP,
                            RelativeDirection.RIGHT);
                    for (String[] slice : GasTurbineBoilerMachine.SLICES) {
                        pattern.slice(slice);
                    }
                    return pattern
                            .where('S', controller(blocks(definition.getBlock())))
                            .where('C', blocks(BOILER_CASING.get())
                                    .or(abilities(PartAbility.IMPORT_FLUIDS).setMinGlobalLimited(1).setMaxGlobalLimited(3, 1))
                                    .or(abilities(PartAbility.EXPORT_FLUIDS).setMinGlobalLimited(1).setMaxGlobalLimited(3, 1))
                                    .or(abilities(PartAbility.MAINTENANCE).setMinGlobalLimited(1).setMaxGlobalLimited(1, 1)))
                            .where('H', blocks(BOILER_CASING.get()))
                            .where(' ', any())
                            .build();
                })
                .workableCasingModel(WFCore.id("block/reactor/gas_turbine_boiler_casing"),
                        WFCore.id("block/multiblock/gas_turbine_boiler"))
                .register();
    }

    private static MachineEntry<MultiblockMachineDefinition> turbine(String id, String lang, GasTurbineSize size, String sheet) {
        return WF_MACHINES.multiblock(id, info -> new GasTurbineMachine(info, size))
                .langValue(lang)
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(size.casing)
                .tooltips(Component.translatable("wfcore.power.gas_turbine.tooltip0"),
                        Component.translatable("wfcore.power.gas_turbine.tooltip1"),
                        Component.translatable("wfcore.power.gas_turbine.tooltip2." + (size == GasTurbineSize.LARGE ? "large" : "small")),
                        Component.translatable("wfcore.power.gas_turbine.tooltip3"))
                .pattern(definition -> {
                    var pattern = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP,
                            RelativeDirection.RIGHT);
                    for (String[] slice : size.slices) {
                        pattern.slice(slice);
                    }
                    return pattern
                            .where('S', controller(blocks(definition.getBlock())))
                            .where('C', blocks(size.casing.get())
                                    .or(abilities(PartAbility.IMPORT_FLUIDS).setMinGlobalLimited(2).setMaxGlobalLimited(4, 2))
                                    .or(abilities(PartAbility.OUTPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(4, 1))
                                    .or(abilities(PartAbility.MAINTENANCE).setMinGlobalLimited(1).setMaxGlobalLimited(1, 1)))
                            .where('H', blocks(size.casing.get()))
                            .where('A', air())
                            .where(' ', any())
                            .build();
                })
                .workableCasingModel(GTCEu.id("block/casings/" + sheet), WFCore.id("block/multiblock/gas_turbine"))
                .register();
    }

    private static void fuel(String fluid, double energy, double flame) {
        TUNING.addFuel(ResourceLocation.fromNamespaceAndPath("gtceu", fluid + "_bucket")).with(ENERGY, energy)
                .with(FLAME, flame);
    }

    public static void addRecipes(RecipeOutput provider) {
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/gas_turbine/small_controller"), SMALL.asStack(),
                "PRP", "OHO", "PCP",
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Steel), 'R', new MaterialEntry(TagPrefix.rotor, GTMaterials.Steel),
                'O', GTItems.ELECTRIC_PUMP_MV.asStack(), 'H', GTMachines.HULL[GTValues.MV].asStack(), 'C', CustomTags.MV_CIRCUITS);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/gas_turbine/controller"))
                .inputItems(GTMachines.HULL[GTValues.EV].asStack())
                .inputItems(SMALL.asStack())
                .inputItems(CustomTags.EV_CIRCUITS, 4)
                .inputItems(GTItems.ELECTRIC_PUMP_EV, 2)
                .inputItems(TagPrefix.plate, GTMaterials.Titanium, 8)
                .outputItems(GAS_TURBINE.asStack())
                .duration(600).EUt(GTValues.VA[GTValues.EV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/gas_turbine/boiler"))
                .inputItems(GTMachines.HULL[GTValues.EV].asStack())
                .inputItems(CustomTags.EV_CIRCUITS, 2)
                .inputItems(GTItems.ELECTRIC_PUMP_EV, 2)
                .inputItems(TagPrefix.plate, GTMaterials.StainlessSteel, 8)
                .outputItems(BOILER.asStack())
                .duration(400).EUt(GTValues.VA[GTValues.EV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/gas_turbine/boiler_casing"))
                .circuitMeta(2)
                .inputItems(TagPrefix.plate, GTMaterials.StainlessSteel, 4)
                .inputItems(TagPrefix.plate, GTMaterials.Steel, 2)
                .outputItems(BOILER_CASING.asStack(4))
                .duration(100).EUt(GTValues.VA[GTValues.HV]).save(provider);
    }
}
