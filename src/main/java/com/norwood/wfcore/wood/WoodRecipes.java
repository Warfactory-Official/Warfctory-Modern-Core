package com.norwood.wfcore.wood;

import net.minecraft.data.recipes.RecipeOutput;

import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.data.recipe.WoodTypeEntry;
import com.gregtechceu.gtceu.data.recipe.misc.WoodMachineRecipes;

import com.norwood.wfcore.WFCore;

/** GregTech's rubber log processing for {@link RubberSpecies}. */
public final class WoodRecipes {

    private WoodRecipes() {}

    public static void addRecipes(RecipeOutput provider) {
        add(provider, RubberSpecies.PANAMA_RUBBER);
        add(provider, RubberSpecies.RUBBER_FIG);
        PyrolyseCharcoal.addRecipes(provider);
    }

    private static void add(RecipeOutput provider, RubberSpecies species) {
        WoodMachineRecipes.registerWoodTypeRecipe(provider,
                new WoodTypeEntry.Builder(WFCore.MOD_ID, species.name)
                        .planks(species.planks.asItem(), null)
                        .logTag(species.logTag)
                        .log(species.log.asItem()).addCharcoalRecipe()
                        .strippedLog(species.strippedLog.asItem())
                        .build());

        GTRecipeTypes.EXTRACTOR_RECIPES.recipeBuilder(WFCore.id("raw_rubber_from_" + species.name + "_log"))
                .inputItems(species.log.asStack())
                .outputItems(TagPrefix.dust, GTMaterials.RawRubber)
                .duration(300).EUt(2)
                .save(provider);

        GTRecipeTypes.CENTRIFUGE_RECIPES.recipeBuilder(WFCore.id(species.name + "_log_separation"))
                .inputItems(species.log.asStack())
                .chancedOutput(GTItems.STICKY_RESIN.asStack(), 6400)
                .chancedOutput(GTItems.PLANT_BALL.asStack(), 4000)
                .chancedOutput(TagPrefix.dust, GTMaterials.Carbon, 3000)
                .chancedOutput(TagPrefix.dust, GTMaterials.Wood, 3000)
                .outputFluids(GTMaterials.Methane.get().getFluid(60))
                .duration(200).EUt(5)
                .save(provider);
    }
}
