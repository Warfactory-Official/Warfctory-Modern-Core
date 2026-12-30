package com.norwood.wfcore.power.greenhouse;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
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

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;

import net.neoforged.neoforge.common.Tags;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorTuning;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** Growing tower. A crop's row is keyed by its seed, the harvest is what the seed turns into; a fertiliser's by its item. */
public final class GreenhouseContent {

    public static final ReactorTuning TUNING = ReactorTuning.create("greenhouse");
    public static final ReactorTuning FERTILISER = ReactorTuning.create("greenhouse_fertiliser");

    static final ReactorTuning.Setting DRIVE = TUNING.setting("drive_eu_per_tick", 8);
    static final ReactorTuning.Setting LAMPS = TUNING.setting("lamps_at_night_eu_per_tick", 48);
    static final ReactorTuning.Setting UNLIT = TUNING.setting("growth_without_light", 0.1);
    static final ReactorTuning.Setting WATER = TUNING.setting("water_mb_per_tick_and_tray", 1);
    static final ReactorTuning.Setting COLDEST = TUNING.setting("coldest_celsius", 0);
    static final ReactorTuning.Setting HOTTEST = TUNING.setting("hottest_celsius", 40);
    static final ReactorTuning.Setting HEATING = TUNING.setting("heating_eu_per_tick_and_degree", 6);
    static final ReactorTuning.Setting GAS = TUNING.setting("carbon_dioxide_mb_per_tick", 4);
    static final ReactorTuning.Setting GAS_GAIN = TUNING.setting("growth_with_carbon_dioxide", 1.5);
    static final ReactorTuning.Setting SMOKE_GAIN = TUNING.setting("growth_with_exhaust", 1.25);
    static final ReactorTuning.Setting SMOKE_REACH = TUNING.setting("exhaust_reach_blocks", 12);
    static final ReactorTuning.Setting WORN = TUNING.setting("soil_worn_by_same_kind", 0.15);
    static final ReactorTuning.Setting RESTED = TUNING.setting("soil_rested_by_other_kind", 0.3);
    static final ReactorTuning.Setting FERTILISE_BELOW = TUNING.setting("fertilise_below", 0.5);

    static final ReactorTuning.Column SECONDS = TUNING.column("seconds", 100);
    static final ReactorTuning.Column YIELD = TUNING.column("yield", 4);
    static final ReactorTuning.Column KIND = TUNING.column("kind", 0);
    static final ReactorTuning.Column SOIL = FERTILISER.column("soil", 0.25);

    private static final int GRASS = 1, ROOT = 2, VINE = 3, SHRUB = 4, FUNGUS = 5, TREE = 6;

    public static MachineEntry<MultiblockMachineDefinition> TOWER;

    private GreenhouseContent() {}

    public static void init() {
        crop("wheat_seeds", "wheat", 90, 4, GRASS);
        crop("sugar_cane", "sugar_cane", 80, 4, GRASS);
        crop("bamboo", "bamboo", 60, 8, GRASS);
        crop("carrot", "carrot", 90, 4, ROOT);
        crop("potato", "potato", 90, 5, ROOT);
        crop("beetroot_seeds", "beetroot", 90, 4, ROOT);
        crop("melon_seeds", "melon_slice", 120, 8, VINE);
        crop("pumpkin_seeds", "pumpkin", 120, 2, VINE);
        crop("sweet_berries", "sweet_berries", 90, 5, SHRUB);
        crop("cactus", "cactus", 100, 3, SHRUB);
        crop("nether_wart", "nether_wart", 150, 3, FUNGUS);
        crop("red_mushroom", "red_mushroom", 120, 3, FUNGUS);
        crop("brown_mushroom", "brown_mushroom", 120, 3, FUNGUS);
        for (String wood : new String[] { "oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "cherry" }) crop(wood + "_sapling", wood + "_log", 150, 8, TREE);
        TUNING.addFuel(GTCEu.id("rubber_sapling")).with(SECONDS, 150).with(YIELD, 6).with(KIND, TREE).spent(GTCEu.id("rubber_log"));
        FERTILISER.addFuel(ResourceLocation.withDefaultNamespace("bone_meal")).with(SOIL, 0.25);
        FERTILISER.addFuel(GTCEu.id("fertilizer")).with(SOIL, 0.6);

        TOWER = WF_MACHINES.multiblock("greenhouse", GreenhouseMachine::new)
                .langValue("Growing Tower")
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(GTBlocks.CASING_STEEL_SOLID)
                .tooltips(Component.translatable("wfcore.power.greenhouse.tooltip0"),
                        Component.translatable("wfcore.power.greenhouse.tooltip1"),
                        Component.translatable("wfcore.power.greenhouse.tooltip2"),
                        Component.translatable("wfcore.power.greenhouse.tooltip3"))
                .pattern(definition -> {
                    var pattern = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP, RelativeDirection.RIGHT);
                    for (String[] slice : GreenhouseShape.SLICES) pattern.slice(slice);
                    return pattern
                            .where('S', controller(blocks(definition.getBlock())))
                            .where('B', blocks(GTBlocks.LIGHT_CONCRETE.get()))
                            .where('C', blocks(GTBlocks.CASING_STEEL_SOLID.get())
                                    .or(abilities(PartAbility.INPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1))
                                    .or(abilities(PartAbility.IMPORT_FLUIDS).setMinGlobalLimited(1).setMaxGlobalLimited(3, 1))
                                    .or(abilities(PartAbility.IMPORT_ITEMS).setMaxGlobalLimited(2, 1))
                                    .or(abilities(PartAbility.EXPORT_ITEMS).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1))
                                    .or(abilities(PartAbility.MAINTENANCE).setMinGlobalLimited(1).setMaxGlobalLimited(1, 1)))
                            .where('G', blockTag(Tags.Blocks.GLASS_BLOCKS))
                            .where('R', blocks(GTBlocks.CASING_STEEL_SOLID.get()))
                            .where('#', air())
                            .where(' ', any())
                            .build();
                })
                .workableCasingModel(GTCEu.id("block/casings/solid/machine_casing_solid_steel"), WFCore.id("block/multiblock/greenhouse"))
                .register();
    }

    private static void crop(String seed, String harvest, double seconds, double yield, int kind) {
        TUNING.addFuel(ResourceLocation.withDefaultNamespace(seed)).with(SECONDS, seconds).with(YIELD, yield).with(KIND, kind).spent(ResourceLocation.withDefaultNamespace(harvest));
    }

    public static void addRecipes(RecipeOutput provider) {
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("greenhouse/tower"))
                .inputItems(GTMachines.HULL[GTValues.LV].asStack())
                .inputItems(GTItems.ELECTRIC_MOTOR_LV, 2)
                .inputItems(GTItems.ELECTRIC_PUMP_LV, 2)
                .inputItems(CustomTags.LV_CIRCUITS, 4)
                .inputItems(TagPrefix.rod, GTMaterials.Steel, 16)
                .inputItems(Items.FLOWER_POT, 8)
                .outputItems(TOWER.asStack())
                .duration(400).EUt(GTValues.VA[GTValues.LV]).save(provider);
    }
}
