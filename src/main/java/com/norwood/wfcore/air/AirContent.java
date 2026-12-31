package com.norwood.wfcore.air;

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

import com.tterrag.registrate.util.entry.ItemEntry;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorTuning;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** The air collector and its filters. */
public final class AirContent {

    public static final ReactorTuning TUNING = ReactorTuning.create("air_collector");

    static final ReactorTuning.Setting AIR = TUNING.setting("air_mb_per_tick_and_fan", 20);
    static final ReactorTuning.Setting FAN_EU = TUNING.setting("fan_eu_per_tick", 32);
    static final ReactorTuning.Setting COLD_EU = TUNING.setting("cold_eu_per_mb", 6.4);
    static final ReactorTuning.Setting CHILL_MINUTES = TUNING.setting("minutes_to_cool_down", 10);
    static final ReactorTuning.Setting WARM_MINUTES = TUNING.setting("minutes_to_warm_up", 30);
    static final ReactorTuning.Setting COLD_PER_DEGREE = TUNING.setting("power_per_degree_of_climate", 0.005);
    static final ReactorTuning.Setting CLIMATE_MOST = TUNING.setting("power_most_by_climate", 0.15);
    static final ReactorTuning.Setting PUREST = TUNING.setting("yield_at_last_cut", 0.25);
    static final ReactorTuning.Setting FILTER_MINUTES = TUNING.setting("filter_minutes", 60);
    static final ReactorTuning.Setting CLOGGED_FLOW = TUNING.setting("flow_through_clogged_filter", 0.3);
    static final ReactorTuning.Setting FAN_WEAR_SECONDS = TUNING.setting("fan_seconds_per_damage", 10);
    static final ReactorTuning.Setting GRIT_WEAR = TUNING.setting("fan_wear_without_filters", 8);
    static final ReactorTuning.Setting SMOKE_REACH = TUNING.setting("exhaust_reach_blocks", 24);
    static final ReactorTuning.Setting SMOKE_DUST = TUNING.setting("dust_per_exhaust", 0.75);
    static final ReactorTuning.Setting DESERT_DUST = TUNING.setting("dust_in_deserts", 2.5);
    static final ReactorTuning.Setting SEA_DUST = TUNING.setting("dust_at_sea", 0.5);
    static final ReactorTuning.Setting DUST_MOST = TUNING.setting("dust_most", 6);
    static final ReactorTuning.Setting THIN_SCALE = TUNING.setting("height_scale_of_thin_air", 500);
    static final ReactorTuning.Setting THINNEST = TUNING.setting("density_least", 0.5);
    static final ReactorTuning.Setting LIGHT_GAS_HEIGHT = TUNING.setting("height_of_light_gases", 100);
    static final ReactorTuning.Setting ROOFED_FLOW = TUNING.setting("flow_under_a_roof", 0.6);
    static final ReactorTuning.Setting CAVE_DEPTH = TUNING.setting("cave_depth_below_sea", 10);

    private static final int FILTER_DIRT = 1000;

    public static ItemEntry<Item> FILTER, CLOGGED;
    public static MachineEntry<MultiblockMachineDefinition> COLLECTOR;

    private AirContent() {}

    public static void init() {
        FILTER = WF_MACHINES.item("intake_filter", Item::new)
                .lang("Intake Filter")
                .properties(p -> p.durability(FILTER_DIRT).setNoRepair())
                .model((ctx, prov) -> prov.generated(ctx, WFCore.id("item/intake_filter")))
                .register();
        CLOGGED = WF_MACHINES.item("clogged_intake_filter", Item::new)
                .lang("Clogged Intake Filter")
                .model((ctx, prov) -> prov.generated(ctx, WFCore.id("item/clogged_intake_filter")))
                .register();

        COLLECTOR = WF_MACHINES.multiblock("air_collector", AirCollectorMachine::new)
                .langValue("Air Collector")
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(GTBlocks.CASING_ALUMINIUM_FROSTPROOF)
                .tooltips(Component.translatable("wfcore.air.tooltip0"),
                        Component.translatable("wfcore.air.tooltip1"),
                        Component.translatable("wfcore.air.tooltip2"),
                        Component.translatable("wfcore.air.tooltip3"))
                .pattern(definition -> {
                    var pattern = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP, RelativeDirection.RIGHT);
                    for (String[] slice : AirShape.SLICES) pattern.slice(slice);
                    return pattern
                            .where('S', controller(blocks(definition.getBlock())))
                            .where('C', blocks(GTBlocks.CASING_ALUMINIUM_FROSTPROOF.get())
                                    .or(abilities(PartAbility.INPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1))
                                    .or(abilities(PartAbility.IMPORT_ITEMS).setMaxGlobalLimited(1, 1))
                                    .or(abilities(PartAbility.EXPORT_ITEMS).setMaxGlobalLimited(1, 1))
                                    .or(abilities(PartAbility.EXPORT_FLUIDS).setMinGlobalLimited(1).setMaxGlobalLimited(10, 2))
                                    .or(abilities(PartAbility.MAINTENANCE).setMinGlobalLimited(1).setMaxGlobalLimited(1, 1)))
                            .where('A', blocks(GTBlocks.CASING_ALUMINIUM_FROSTPROOF.get()))
                            .where('N', blocks(GTBlocks.CASING_STAINLESS_CLEAN.get()))
                            .where('P', blocks(GTBlocks.CASING_STEEL_PIPE.get()))
                            .where('B', blocks(GTBlocks.LIGHT_CONCRETE.get()))
                            .where('#', air())
                            .where(' ', any())
                            .build();
                })
                .workableCasingModel(GTCEu.id("block/casings/solid/machine_casing_frost_proof"), WFCore.id("block/multiblock/air_collector"))
                .register();
    }

    public static void addRecipes(RecipeOutput provider) {
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("air/intake_filter"), FILTER.asStack(),
                " R ", "PSP", " R ",
                'R', new MaterialEntry(TagPrefix.rod, GTMaterials.Steel), 'P', Items.PAPER, 'S', Items.STRING);
        GTRecipeTypes.ORE_WASHER_RECIPES.recipeBuilder(WFCore.id("air/wash_intake_filter"))
                .inputItems(CLOGGED.asStack())
                .inputFluids(new net.neoforged.neoforge.fluids.FluidStack(Fluids.WATER, 1000))
                .chancedOutput(FILTER.asStack(), 9000)
                .duration(200).EUt(GTValues.VA[GTValues.LV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("air/collector"))
                .inputItems(GTMachines.HULL[GTValues.HV].asStack())
                .inputItems(GTItems.ELECTRIC_MOTOR_HV, 3)
                .inputItems(GTItems.ELECTRIC_PUMP_HV, 2)
                .inputItems(CustomTags.HV_CIRCUITS, 4)
                .inputItems(TagPrefix.pipeNormalFluid, GTMaterials.StainlessSteel, 4)
                .inputItems(TagPrefix.cableGtSingle, GTMaterials.Gold, 8)
                .outputItems(COLLECTOR.asStack())
                .duration(600).EUt(GTValues.VA[GTValues.HV]).save(provider);
    }
}
