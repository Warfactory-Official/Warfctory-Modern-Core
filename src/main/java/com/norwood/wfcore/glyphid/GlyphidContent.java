package com.norwood.wfcore.glyphid;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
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

import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.entry.ItemEntry;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.wf.wflib.colony.api.EntityGlyphid;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** Glyphid husbandry: a captive queen, incubators for her eggs, a crate that keeps them cold. */
public final class GlyphidContent {

    public static final ReactorTuning FARM_TUNING = ReactorTuning.create("glyphid_farm");
    public static final ReactorTuning INCUBATOR_TUNING = ReactorTuning.create("glyphid_incubator");

    static final ReactorTuning.Setting HARNESS = FARM_TUNING.setting("harness_eu_per_tick", 16);
    static final ReactorTuning.Setting LAY_SECONDS = FARM_TUNING.setting("seconds_per_egg_at_pace_1", 120);
    static final ReactorTuning.Setting FOOD_PER_EGG = FARM_TUNING.setting("food_per_egg", 8);
    static final ReactorTuning.Setting UPKEEP = FARM_TUNING.setting("food_per_minute", 0.5);
    static final ReactorTuning.Setting GROW_MINUTES = FARM_TUNING.setting("minutes_to_grow_a_queen", 20);
    static final ReactorTuning.Setting STARVE_MINUTES = FARM_TUNING.setting("minutes_to_starve", 20);
    static final ReactorTuning.Setting TEMPER_MINUTES = FARM_TUNING.setting("minutes_from_calm_to_loose", 10);
    static final ReactorTuning.Setting UNPOWERED_SECONDS = FARM_TUNING.setting("seconds_from_calm_to_loose_without_power", 90);
    static final ReactorTuning.Setting GAS = FARM_TUNING.setting("nitrous_oxide_mb_per_tick", 1);
    static final ReactorTuning.Setting SEDATION = FARM_TUNING.setting("strain_taken_by_nitrous_oxide", 0.4);
    static final ReactorTuning.Setting BREACH_TIER = FARM_TUNING.setting("nest_tier_after_breakout", 2);
    static final ReactorTuning.Setting BREACH_GUARDS = FARM_TUNING.setting("brawlers_with_the_queen", 6);
    static final ReactorTuning.Setting CHITIN_CHANCE = FARM_TUNING.setting("chitin_chance_per_20_health", 0.5);
    static final ReactorTuning.Setting MOST_CHITIN = FARM_TUNING.setting("most_chitin_per_kill", 8);

    static final ReactorTuning.Setting ALONE = INCUBATOR_TUNING.setting("pace_nearly_empty", 0.5);
    static final ReactorTuning.Setting PACKED = INCUBATOR_TUNING.setting("pace_full", 0.1);
    static final ReactorTuning.Setting UNPOWERED_PACE = INCUBATOR_TUNING.setting("pace_without_power", 0.5);
    static final ReactorTuning.Setting CRATE_EU = INCUBATOR_TUNING.setting("cold_crate_eu_per_tick", 4);

    static final int BELT_TICKS = 80;

    public static ItemEntry<Item> CHITIN;
    public static BlockEntry<Block> CASING;
    public static MachineEntry<MultiblockMachineDefinition> FARM, INCUBATOR;
    public static MachineEntry<MachineDefinition> COLD_CRATE;

    private GlyphidContent() {}

    public static void init() {
        CHITIN = WF_MACHINES.item("glyphid_chitin", Item::new)
                .lang("Glyphid Chitin")
                .model((ctx, prov) -> prov.generated(ctx, WFCore.id("item/glyphid_chitin")))
                .register();
        CASING = ReactorContent.casing("black_nickel_casing", "Black Nickel Casing", "black_nickel_casing");

        FARM = WF_MACHINES.multiblock("glyphid_farm", FarmMachine::new)
                .langValue("Glyphid Farm")
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(CASING)
                .tooltips(Component.translatable("wfcore.glyphid.farm.tooltip0"),
                        Component.translatable("wfcore.glyphid.farm.tooltip1"),
                        Component.translatable("wfcore.glyphid.farm.tooltip2"),
                        Component.translatable("wfcore.glyphid.farm.tooltip3"))
                .pattern(definition -> {
                    var pattern = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP, RelativeDirection.RIGHT);
                    for (String[] slice : FarmShape.SLICES) pattern.slice(slice);
                    return pattern
                            .where('S', controller(blocks(definition.getBlock())))
                            .where('C', blocks(CASING.get())
                                    .or(abilities(PartAbility.INPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(4, 1))
                                    .or(abilities(PartAbility.IMPORT_ITEMS).setMinGlobalLimited(1).setMaxGlobalLimited(4, 1))
                                    .or(abilities(PartAbility.EXPORT_ITEMS).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1))
                                    .or(abilities(PartAbility.IMPORT_FLUIDS).setMaxGlobalLimited(1, 1))
                                    .or(abilities(PartAbility.MAINTENANCE).setMinGlobalLimited(1).setMaxGlobalLimited(1, 1)))
                            .where('N', blocks(CASING.get()))
                            .where('G', blocks(GTBlocks.CASING_GRATE.get()))
                            .where('X', blocks(GTBlocks.CASING_STEEL_GEARBOX.get()))
                            .where('#', air())
                            .where(' ', any())
                            .build();
                })
                .workableCasingModel(WFCore.id("block/reactor/black_nickel_casing"), WFCore.id("block/multiblock/glyphid_farm"))
                .register();

        INCUBATOR = WF_MACHINES.multiblock("glyphid_incubator", IncubatorMachine::new)
                .langValue("Glyphid Incubator")
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(CASING)
                .tooltips(Component.translatable("wfcore.glyphid.incubator.tooltip0", IncubatorShape.LEAST, IncubatorShape.MOST),
                        Component.translatable("wfcore.glyphid.incubator.tooltip1"),
                        Component.translatable("wfcore.glyphid.incubator.tooltip2"))
                .pattern(definition -> MultiblockPatternBuilder.start(RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                        .slice(IncubatorShape.FIRST)
                        .sliceRepeatable(2 * IncubatorShape.LEAST, 2 * IncubatorShape.MOST, IncubatorShape.BAY)
                        .slice(IncubatorShape.LAST)
                        .where('S', controller(blocks(definition.getBlock())))
                        .where('C', blocks(CASING.get())
                                .or(abilities(PartAbility.INPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(4, 1))
                                .or(abilities(PartAbility.IMPORT_ITEMS).setMinGlobalLimited(1).setMaxGlobalLimited(4, 1))
                                .or(abilities(PartAbility.EXPORT_ITEMS).setMaxGlobalLimited(4, 1))
                                .or(abilities(PartAbility.EXPORT_FLUIDS).setMaxGlobalLimited(2, 1))
                                .or(abilities(PartAbility.MAINTENANCE).setMinGlobalLimited(1).setMaxGlobalLimited(1, 1)))
                        .where('N', blocks(CASING.get()))
                        .where('G', blocks(GTBlocks.CASING_GRATE.get()))
                        .where('#', air())
                        .where(' ', any())
                        .build())
                .workableCasingModel(WFCore.id("block/reactor/black_nickel_casing"), WFCore.id("block/multiblock/glyphid_incubator"))
                .register();

        COLD_CRATE = WF_MACHINES.machine("egg_cold_crate", info -> new ColdCrateMachine(info, GTValues.LV))
                .langValue("Egg Cold Crate")
                .rotationState(RotationState.NON_Y_AXIS)
                .tier(GTValues.LV)
                .tooltips(Component.translatable("wfcore.glyphid.crate.tooltip0"), Component.translatable("wfcore.glyphid.crate.tooltip1"))
                .workableTieredHullModel(WFCore.id("block/multiblock/egg_cold_crate"))
                .register();

        NeoForge.EVENT_BUS.addListener(LivingDropsEvent.class, GlyphidContent::shed);
    }

    private static void shed(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof EntityGlyphid bug)) return;
        double plates = Math.min(MOST_CHITIN.get(), CHITIN_CHANCE.get() * bug.getMaxHealth() / 20);
        int count = (int) plates + (bug.getRandom().nextDouble() < plates % 1 ? 1 : 0);
        if (count > 0) event.getDrops().add(new ItemEntity(bug.level(), bug.getX(), bug.getY(), bug.getZ(), CHITIN.asStack(count)));
    }

    public static void addRecipes(RecipeOutput provider) {
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("glyphid/black_nickel_casing"))
                .inputItems(TagPrefix.plate, GTMaterials.Nickel, 6)
                .inputItems(TagPrefix.frameGt, GTMaterials.Steel)
                .inputItems(CHITIN.asStack())
                .outputItems(CASING.asStack(2))
                .duration(50).EUt(GTValues.VH[GTValues.LV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("glyphid/farm"))
                .inputItems(GTMachines.HULL[GTValues.LV].asStack())
                .inputItems(CHITIN.asStack(32))
                .inputItems(GTItems.ELECTRIC_PISTON_LV, 4)
                .inputItems(GTItems.CONVEYOR_MODULE_LV, 2)
                .inputItems(CustomTags.LV_CIRCUITS, 4)
                .inputItems(TagPrefix.cableGtSingle, GTMaterials.Tin, 8)
                .outputItems(FARM.asStack())
                .duration(600).EUt(GTValues.VA[GTValues.LV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("glyphid/incubator"))
                .inputItems(GTMachines.HULL[GTValues.LV].asStack())
                .inputItems(CHITIN.asStack(8))
                .inputItems(GTItems.ROBOT_ARM_LV)
                .inputItems(CustomTags.LV_CIRCUITS, 2)
                .inputItems(TagPrefix.wireGtDouble, GTMaterials.Cupronickel, 8)
                .outputItems(INCUBATOR.asStack())
                .duration(400).EUt(GTValues.VA[GTValues.LV]).save(provider);
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("glyphid/egg_cold_crate"), COLD_CRATE.asStack(),
                "PCP", "PHP", "MWM",
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Aluminium), 'C', CustomTags.LV_CIRCUITS, 'H', GTMachines.HULL[GTValues.LV].asStack(),
                'M', GTItems.ELECTRIC_PUMP_LV.asStack(), 'W', new MaterialEntry(TagPrefix.cableGtSingle, GTMaterials.Tin));
    }
}
