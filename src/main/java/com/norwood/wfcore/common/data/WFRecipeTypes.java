package com.norwood.wfcore.common.data;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;
import com.gregtechceu.gtceu.api.registry.registrate.entry.GTRecipeTypeEntry;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.common.mui.GTGuiTextures;
import com.gregtechceu.gtceu.common.data.GTSoundEntries;


import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.norwood.wfcore.power.heat.HeatRange;
import com.norwood.wfcore.integration.combinedassault.drone.DroneBases;
import com.norwood.wfcore.integration.combinedassault.rail.RailStations;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.recipe.DrillingCustomRecipeLogic;
import com.norwood.wfcore.common.recipe.condition.DepositRecipeCondition;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import static com.norwood.wfcore.WFCore.WF_MACHINES;


/**
 * WFCore recipe types. Recipes are fully
 * programmable from coremods, KubeJS and GroovyScript.
 */
public class WFRecipeTypes {

    public static GTRecipeTypeEntry LARGE_BLAST_FURNACE;
    public static GTRecipeTypeEntry DRILLING;
    public static GTRecipeTypeEntry BASIC_MILL, STAMPING_PRESS, PRECISION_MILL, GUN_TABLE, AMMO_PRESS;
    public static GTRecipeTypeEntry MISSILE_FACTORY;
    public static GTRecipeTypeEntry PRIMITIVE_ALLOYER;
    public static GTRecipeTypeEntry STRANDCASTER;
    public static GTRecipeTypeEntry GAS_EXTRACTOR;
    public static GTRecipeTypeEntry MOB_FARMER;

    public static void init() {
        LARGE_BLAST_FURNACE = WF_MACHINES.recipeType("large_blast_furnace", GTRecipeTypes.MULTIBLOCK)
                .setMaxIOSize(2, 2, 0, 1)
                .UI(builder -> builder.setProgressBar(GTGuiTextures.PROGRESS_ARROW).addRecipeUIModifier(HeatRange::describe))
                .setSound(GTSoundEntries.FURNACE)
                .register();

        DRILLING = WF_MACHINES.recipeType("drilling", GTRecipeTypes.MULTIBLOCK)
                .setMaxIOSize(0, 4, 2, 0)
                .UI(builder -> builder.setProgressBar(GTGuiTextures.PROGRESS_ARROW))
                .setSound(GTSoundEntries.MINER)
                .addCustomRecipeLogic(new DrillingCustomRecipeLogic())
                .register();

        BASIC_MILL = WF_MACHINES.recipeType("basic_mill", GTRecipeTypes.MULTIBLOCK)
                .setMaxIOSize(3, 3, 1, 0)
                .UI(builder -> builder.setProgressBar(GTGuiTextures.PROGRESS_ARROW))
                .register();

        STAMPING_PRESS = WF_MACHINES.recipeType("stamping_press", GTRecipeTypes.MULTIBLOCK)
                .setMaxIOSize(4, 3, 1, 0)
                .UI(builder -> builder.setProgressBar(GTGuiTextures.PROGRESS_ARROW))
                .register();

        PRECISION_MILL = WF_MACHINES.recipeType("precision_mill", GTRecipeTypes.MULTIBLOCK)
                .setMaxIOSize(3, 3, 1, 0)
                .UI(builder -> builder.setProgressBar(GTGuiTextures.PROGRESS_ARROW))
                .register();

        GUN_TABLE = WF_MACHINES.recipeType("gun_table", GTRecipeTypes.MULTIBLOCK)
                .setMaxIOSize(9, 1, 1, 0)
                .UI(builder -> builder.setProgressBar(GTGuiTextures.PROGRESS_ARROW))
                .register();

        AMMO_PRESS = WF_MACHINES.recipeType("ammo_press", GTRecipeTypes.MULTIBLOCK)
                .setMaxIOSize(4, 1, 1, 0)
                .UI(builder -> builder.setProgressBar(GTGuiTextures.PROGRESS_ARROW))
                .register();

        // Missile factory: assembles WFLib missile items (wflib:missile_<preset>) from
        // materials + fuel. Recipes are fully programmable from KubeJS/GroovyScript like the others.
        MISSILE_FACTORY = WF_MACHINES.recipeType("missile_factory", GTRecipeTypes.MULTIBLOCK)
                .setMaxIOSize(9, 1, 2, 0)
                .UI(builder -> builder.setProgressBar(GTGuiTextures.PROGRESS_ARROW))
                .setSound(GTSoundEntries.ASSEMBLER)
                .register();

        PRIMITIVE_ALLOYER = WF_MACHINES.recipeType("primitive_alloyer", GTRecipeTypes.MULTIBLOCK)
                .setMaxIOSize(2, 0, 0, 1)
                .UI(builder -> builder.setProgressBar(GTGuiTextures.PROGRESS_ARROW).addRecipeUIModifier(HeatRange::describe))
                .setSound(GTSoundEntries.FURNACE)
                .register();

        // Two fluid inputs are allowed so the runtime-added water coolant (see StrandcasterMachine) fits.
        STRANDCASTER = WF_MACHINES.recipeType("strandcaster", GTRecipeTypes.MULTIBLOCK)
                .setMaxIOSize(0, 1, 2, 0)
                .UI(builder -> builder.setProgressBar(GTGuiTextures.PROGRESS_ARROW))
                .setSound(GTSoundEntries.COOLING)
                .register();

        // Gas Extractor: an air/gas collector. Which gas to collect is selected with a Programmed Circuit in
        // the Item Input Bus (recipes gate on it via `.circuit(n)`), which is a not-consumed item input — so
        // item inputs are sized for the circuit plus a couple of real inputs. It can also process items+fluids
        // and outputs both. Recipes are authored entirely in KubeJS on `wfcore:gas_extractor`.
        GAS_EXTRACTOR = WF_MACHINES.recipeType("gas_extractor", GTRecipeTypes.MULTIBLOCK)
                .setMaxIOSize(3, 3, 3, 3)
                .UI(builder -> builder.setProgressBar(GTGuiTextures.PROGRESS_ARROW))
                .setSound(GTSoundEntries.COMPRESSOR)
                .register();


        MOB_FARMER = WF_MACHINES.recipeType("mob_farmer", GTRecipeTypes.MULTIBLOCK)
                .setMaxIOSize(2, 6, 1, 0)
                .UI(builder -> builder.setProgressBar(GTGuiTextures.PROGRESS_ARROW))
                .setSound(GTSoundEntries.MACERATOR)
                .register();
    }

    public static void addDefaultRecipes(RecipeOutput provider) {
        addSteelRecipes(provider);

        addDrillingRecipe(provider, "drill_iron_deposit", "iron_deposit", Items.RAW_IRON);
        addDrillingRecipe(provider, "drill_copper_deposit", "copper_deposit", Items.RAW_COPPER);
        addDrillingRecipe(provider, "drill_gold_deposit", "gold_deposit", Items.RAW_GOLD);
        for (String[] d : com.norwood.wfcore.common.deposit.WFDeposits.ECONOMY) {
            addDrillingRecipe(provider, "drill_" + d[0] + "_deposit", d[0] + "_deposit",
                    ChemicalHelper.get(TagPrefix.rawOre, com.norwood.wfcore.common.deposit.WFDeposits.material(d[1]))
                            .getItem());
        }

        DRILLING.recipeBuilder(WFCore.id("drill_iron_deposit_boosted"))
                .inputFluids(GTMaterials.DrillingFluid, 100)
                .outputItems(Items.RAW_IRON, 2)
                .chancedOutput(new ItemStack(Items.RAW_GOLD), 1000)
                .EUt(GTValues.VA[GTValues.LV])
                .duration(100)
                .addCondition(new DepositRecipeCondition(WFCore.id("iron_deposit").toString()))
                .save(provider);


        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("unfired_fire_clay_fluid_pipe"),
                ChemicalHelper.get(TagPrefix.pipeNormalFluid, WFMaterials.UnfiredFireClay, 4),
                "CCC", "w r", 'C', Items.CLAY_BALL);

        VanillaRecipeHelper.addSmeltingRecipe(provider, WFCore.id("fire_clay_fluid_pipe"),
                ChemicalHelper.get(TagPrefix.pipeNormalFluid, WFMaterials.UnfiredFireClay),
                ChemicalHelper.get(TagPrefix.pipeNormalFluid, WFMaterials.FireClay), 0.0f);

        addFoundryRecipes(provider);
        addMoldRecipes(provider);

        // No hardcoded missile-factory recipes: the Missile Factory ships empty and its recipes are authored
        // entirely in KubeJS on wfcore:missile_factory. The dev/test set lives in
        // run/kubejs/server_scripts/wfcore_missile_factory.js (copy into the modpack for prod).

        if (RailStations.isLoaded()) {
            RailStations.addRecipes(provider);
            DroneBases.addRecipes(provider);
        }
        addPrimitiveAlloyerRecipes(provider);
        addStrandcasterRecipes(provider);

        // TODO: radar controller has no recipe.
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("seismic_radar"),
                WFMachines.SEISMIC_RADAR.asStack(), "SCS", "PHP", "GCG",
                'S', GTItems.SENSOR_MV, 'C', CustomTags.MV_CIRCUITS,
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Aluminium),
                'H', GTMachines.HULL[GTValues.MV].asStack(),
                'G', new MaterialEntry(TagPrefix.gear, GTMaterials.Steel));
    }

    /**
     * The foundry casting blocks. The molds themselves are GregTech's own {@code SHAPE_MOLD_*} items (see
     * {@link FoundryMolds}), so they keep their stock GT recipes — nothing to add here.
     */
    private static void addFoundryRecipes(RecipeOutput provider) {
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("foundry_basin"),
                WFBlocks.FOUNDRY_BASIN.asStack(),
                "B B", "B B", "BBB", 'B', new ItemStack(Items.BRICKS));
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("foundry_mold_caster"),
                WFBlocks.FOUNDRY_MOLD_CASTER.asStack(),
                "B B", "BBB", 'B', new ItemStack(Items.BRICKS));
    }

    /**
     * WFCore's fire clay molds (see {@link WFMolds}): each shape's clay-ball {@link WFMolds.Shape#pattern}
     * crafts the raw {@code clay_*_mold}, which is then smelted into the reusable {@code fireclay_*_mold} — a
     * clay-then-fire flow that needs no machines, so the foundry can be bootstrapped early. The per-shape
     * patterns are all distinct, so the ten shaped recipes never collide.
     */
    private static void addMoldRecipes(RecipeOutput provider) {
        for (WFMolds.Shape shape : WFMolds.Shape.values()) {
            // Shape clay balls into the raw mold: pattern rows, then the 'C' -> clay ball key.
            Object[] args = new Object[shape.pattern.length + 2];
            System.arraycopy(shape.pattern, 0, args, 0, shape.pattern.length);
            args[shape.pattern.length] = 'C';
            args[shape.pattern.length + 1] = new ItemStack(Items.CLAY_BALL);
            VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id(shape.unfiredId()),
                    WFMolds.UNFIRED.get(shape).asStack(), args);

            // Fire it in a furnace: raw clay mold -> reusable fire clay mold.
            VanillaRecipeHelper.addSmeltingRecipe(provider, WFCore.id(shape.firedId()),
                    WFMolds.UNFIRED.get(shape).asStack(), WFMolds.FIRED.get(shape).asStack(), 0.0f);
        }
    }

    private static final int ALLOY_BATCH = 16;

    /** GregTech's primitive blast furnace recipes in four fifths of the time. */
    private static void addSteelRecipes(RecipeOutput provider) {
        for (Material iron : new Material[] { GTMaterials.Iron.get(), GTMaterials.WroughtIron.get() }) {
            boolean wrought = iron == GTMaterials.WroughtIron.get();
            for (Material fuel : new Material[] { GTMaterials.Coal.get(), GTMaterials.Charcoal.get(), GTMaterials.Coke.get() }) {
                boolean coke = fuel == GTMaterials.Coke.get();
                int ticks = wrought ? coke ? 480 : 640 : coke ? 1200 : 1440, needs = coke ? 1 : 2;
                for (TagPrefix form : new TagPrefix[] { TagPrefix.gem.get(), TagPrefix.dust.get(), TagPrefix.block.get() }) {
                    boolean block = form == TagPrefix.block.get();
                    var recipe = LARGE_BLAST_FURNACE.recipeBuilder(WFCore.id("steel_from_" + iron.getName() + "_and_" + fuel.getName() + "_" + form.name))
                            .inputItems(block ? TagPrefix.block : TagPrefix.ingot, iron)
                            .inputItems(form, fuel, needs)
                            .outputItems(block ? TagPrefix.block : TagPrefix.ingot, GTMaterials.Steel)
                            .addData(HeatRange.FROM, 1400).addData(HeatRange.TO, 1550).addData(HeatRange.SLAG, "wfcore:steel_slag")
                            .duration(block ? 9 * ticks : ticks);
                    if (block) recipe.outputItems(TagPrefix.dust, coke ? GTMaterials.Ash : GTMaterials.DarkAsh, needs);
                    else if (coke) recipe.chancedOutput(TagPrefix.dust, GTMaterials.Ash, "1/9");
                    else recipe.outputItems(TagPrefix.dustTiny, GTMaterials.DarkAsh, 2);
                    recipe.save(provider);
                }
            }
        }
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("large_blast_furnace"), WFMachines.LARGE_BLAST_FURNACE.asStack(), "PBP", "BhB", "PBP",
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Iron), 'B', GTBlocks.CASING_PRIMITIVE_BRICKS.asStack());
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("primitive_alloyer"), WFMachines.PRIMITIVE_ALLOYER.asStack(), "PBP", "BhB", "PBP",
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Copper), 'B', GTBlocks.CASING_PRIMITIVE_BRICKS.asStack());
    }


    private static void addPrimitiveAlloyerRecipes(RecipeOutput provider) {
        PRIMITIVE_ALLOYER.recipeBuilder(WFCore.id("brass"))
                .inputItems(TagPrefix.ingot, GTMaterials.Copper, 3 * ALLOY_BATCH)
                .inputItems(TagPrefix.ingot, GTMaterials.Zinc, 1 * ALLOY_BATCH)
                .outputFluids(GTMaterials.Brass.getFluid(576 * ALLOY_BATCH))
                .addData(HeatRange.FROM, 900).addData(HeatRange.TO, 1050).addData(HeatRange.SLAG, "wfcore:brass_slag")
                .duration(80)
                .save(provider);

        PRIMITIVE_ALLOYER.recipeBuilder(WFCore.id("bronze"))
                .inputItems(TagPrefix.ingot, GTMaterials.Copper, 3 * ALLOY_BATCH)
                .inputItems(TagPrefix.ingot, GTMaterials.Tin, 1 * ALLOY_BATCH)
                .outputFluids(GTMaterials.Bronze.getFluid(576 * ALLOY_BATCH))
                .addData(HeatRange.FROM, 950).addData(HeatRange.TO, 1100).addData(HeatRange.SLAG, "wfcore:bronze_slag")
                .duration(80)
                .save(provider);

        PRIMITIVE_ALLOYER.recipeBuilder(WFCore.id("red_alloy"))
                .inputItems(TagPrefix.ingot, GTMaterials.Copper, 1 * ALLOY_BATCH)
                .inputItems(TagPrefix.dust, GTMaterials.Redstone, 4 * ALLOY_BATCH)
                .outputFluids(GTMaterials.RedAlloy.getFluid(144 * ALLOY_BATCH))
                .addData(HeatRange.FROM, 1080).addData(HeatRange.TO, 1230).addData(HeatRange.SLAG, "wfcore:red_alloy_slag")
                .duration(20)
                .save(provider);
    }


    private static void addStrandcasterRecipes(RecipeOutput provider) {
        cast(provider, "steel_ingot", GTMaterials.Steel.value());
        cast(provider, "brass_ingot", GTMaterials.Brass.value());
        cast(provider, "bronze_ingot", GTMaterials.Bronze.value());
        cast(provider, "red_alloy_ingot", GTMaterials.RedAlloy.value());
    }

    private static void cast(RecipeOutput provider, String id,
                            Material alloy) {
        STRANDCASTER.recipeBuilder(WFCore.id(id))
                .inputFluids(alloy.getFluid(144 * ALLOY_BATCH))
                .inputFluids(new FluidStack(Fluids.WATER,100 * ALLOY_BATCH))
                .outputItems(TagPrefix.ingot, alloy, ALLOY_BATCH)
                .duration(120)
                .save(provider);
    }

    private static void addDrillingRecipe(RecipeOutput provider, String recipeId, String deposit,
                                          Item output) {
        DRILLING.recipeBuilder(WFCore.id(recipeId))
                .outputItems(output)
                .EUt(GTValues.VA[GTValues.LV])
                .duration(200)
                .addCondition(new DepositRecipeCondition(WFCore.id(deposit).toString()))
                .save(provider);
    }
}
