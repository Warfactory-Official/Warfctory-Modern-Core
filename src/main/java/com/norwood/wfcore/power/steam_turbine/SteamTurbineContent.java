package com.norwood.wfcore.power.steam_turbine;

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

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorTuning;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

public final class SteamTurbineContent {

    public static final ReactorTuning TUNING = ReactorTuning.create("steam_turbine");

    /** Optimal mB/t of each stage for a rotor of 100 % power. */
    static final ReactorTuning.Setting[] STAGE_FLOW = {
            TUNING.setting("supercritical_optimal_mb", 43),
            TUNING.setting("superheated_optimal_mb", 130),
            TUNING.setting("high_pressure_optimal_mb", 390),
            TUNING.setting("low_pressure_optimal_mb", 1_170) };
    static final ReactorTuning.Setting SIZE_EXPONENT = TUNING.setting("rotor_flow_power_exponent", 3);
    /** The small turbine: high pressure, plain steam. */
    static final ReactorTuning.Setting[] SMALL_FLOW = {
            TUNING.setting("small_high_pressure_optimal_mb", 80),
            TUNING.setting("small_low_pressure_optimal_mb", 240) };
    static final ReactorTuning.Setting SMALL_EXPONENT = TUNING.setting("small_rotor_flow_power_exponent", 1);
    static final ReactorTuning.Setting SMALL_INERTIA = TUNING.setting("small_inertia_share", 0.3);
    static final ReactorTuning.Setting ROTOR_LOSS = TUNING.setting("loss_at_100_rotor_efficiency", 0.1);
    /** Pipes deliver in bursts; waiting steam is spread over this many ticks. */
    static final ReactorTuning.Setting CHEST_TICKS = TUNING.setting("steam_chest_ticks", 10);
    static final ReactorTuning.Setting OVERFEED = TUNING.setting("max_flow_over_optimal", 1.5);
    static final ReactorTuning.Setting OVERFEED_PENALTY = TUNING.setting("overfeed_penalty", 0.5);
    static final ReactorTuning.Setting WATER_RETURN = TUNING.setting("condensate_fraction", 0.8);
    static final ReactorTuning.Setting HOT_WATER_LOSS = TUNING.setting("hot_site_condensate_fraction_less", 0.1);
    static final ReactorTuning.Setting SITE_OUTPUT = TUNING.setting("output_per_celsius_beyond_mild", 0.003);
    static final ReactorTuning.Setting SITE_OUTPUT_MAX = TUNING.setting("climate_max_change", 0.03);
    static final ReactorTuning.Setting FROST_SPIN = TUNING.setting("longer_spin_up_share_per_celsius_cold", 0.02);
    static final ReactorTuning.Setting FROST_SPIN_MAX = TUNING.setting("longer_spin_up_share_max", 0.5);
    /** For a rotor of 100 % power; grows with the rotor's flow. */
    static final ReactorTuning.Setting INERTIA = TUNING.setting("eu_stored_per_stage_at_rated_speed", 68_000);
    static final ReactorTuning.Setting FRICTION = TUNING.setting("friction_loss_fraction", 0.00005);
    static final ReactorTuning.Setting WINDAGE = TUNING.setting("windage_loss_fraction", 0.0001);
    static final ReactorTuning.Setting SYNC_SPEED = TUNING.setting("generating_speed", 0.7);
    static final ReactorTuning.Setting TRIP_SPEED = TUNING.setting("trip_warning_speed", 1.15);
    static final ReactorTuning.Setting BURST_SPEED = TUNING.setting("rotor_throw_speed", 1.35);
    static final ReactorTuning.Setting RATED_RPM = TUNING.setting("rated_rpm", 3_000);
    static final ReactorTuning.Setting LUBRICANT = TUNING.setting("lubricant_mb_per_second", 1);
    static final ReactorTuning.Setting DRY_TICKS = TUNING.setting("dry_bearing_life_ticks", 6_000);
    static final ReactorTuning.Setting WEAR_WARNING = TUNING.setting("bearing_warning_wear", 0.7);
    static final ReactorTuning.Setting REPACK = TUNING.setting("repack_lubricant_mb", 1_000);
    static final ReactorTuning.Setting ROTOR_WEAR_TICKS = TUNING.setting("rotor_ticks_per_damage", 200);
    static final ReactorTuning.Setting BURST_POWER = TUNING.setting("throw_explosion_power", 4);
    static final ReactorTuning.Setting DEBRIS = TUNING.setting("throw_debris_blocks", 12);

    public static MachineEntry<MultiblockMachineDefinition> STEAM_TURBINE, SMALL;

    private SteamTurbineContent() {}

    public static void init() {
        SMALL = turbine("steam_turbine_small", "Small Steam Turbine", SteamTurbineSize.SMALL, "solid/machine_casing_bronze_plated_bricks");
        STEAM_TURBINE = turbine("steam_turbine", "Staged Steam Turbine", SteamTurbineSize.LARGE, "mechanic/machine_casing_turbine_steel");
    }

    private static MachineEntry<MultiblockMachineDefinition> turbine(String id, String lang, SteamTurbineSize size, String sheet) {
        boolean large = size == SteamTurbineSize.LARGE;
        return WF_MACHINES.multiblock(id, info -> new SteamTurbineMachine(info, size))
                .langValue(lang)
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(size.casing)
                .tooltips(Component.translatable("wfcore.power.steam_turbine.tooltip0"),
                        Component.translatable("wfcore.power.steam_turbine.tooltip1"),
                        Component.translatable("wfcore.power.steam_turbine.tooltip2." + (large ? "large" : "small")),
                        Component.translatable("wfcore.power.steam_turbine.tooltip3"))
                .pattern(definition -> {
                    var pattern = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP,
                            RelativeDirection.RIGHT);
                    for (String[] slice : size.slices) {
                        pattern.slice(slice);
                    }
                    var casing = blocks(size.casing.get());
                    return pattern
                            .where('S', controller(blocks(definition.getBlock())))
                            .where('C', large ? casing
                                    .or(abilities(PartAbility.IMPORT_FLUIDS).setMinGlobalLimited(1).setMaxGlobalLimited(6, 2))
                                    .or(abilities(PartAbility.EXPORT_FLUIDS).setMinGlobalLimited(1).setMaxGlobalLimited(6, 2))
                                    .or(abilities(PartAbility.OUTPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(4, 1))
                                    .or(abilities(PartAbility.MAINTENANCE).setMinGlobalLimited(1).setMaxGlobalLimited(1, 1)) :
                                    casing.or(abilities(PartAbility.IMPORT_FLUIDS).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1))
                                            .or(abilities(PartAbility.EXPORT_FLUIDS).setMaxGlobalLimited(2, 1))
                                            .or(abilities(PartAbility.OUTPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(4, 1)))
                            .where('H', blocks(size.casing.get()))
                            .where('A', air())
                            .where(' ', any())
                            .build();
                })
                .workableCasingModel(GTCEu.id("block/casings/" + sheet), WFCore.id("block/multiblock/steam_turbine"))
                .register();
    }

    public static void addRecipes(RecipeOutput provider) {
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/steam_turbine/small_controller"), SMALL.asStack(),
                "PRP", "GBG", "PCP",
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Bronze), 'R', new MaterialEntry(TagPrefix.rotor, GTMaterials.Bronze),
                'G', new MaterialEntry(TagPrefix.gear, GTMaterials.Bronze), 'B', GTBlocks.CASING_BRONZE_BRICKS.asStack(),
                'C', CustomTags.ULV_CIRCUITS);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/steam_turbine/controller"))
                .inputItems(GTMachines.HULL[GTValues.MV].asStack())
                .inputItems(SMALL.asStack())
                .inputItems(CustomTags.MV_CIRCUITS, 4)
                .inputItems(GTItems.ELECTRIC_MOTOR_MV, 4)
                .inputItems(TagPrefix.gear, GTMaterials.Steel, 4)
                .outputItems(STEAM_TURBINE.asStack())
                .duration(600).EUt(GTValues.VA[GTValues.MV]).save(provider);
    }
}
