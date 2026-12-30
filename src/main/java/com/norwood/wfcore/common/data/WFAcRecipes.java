package com.norwood.wfcore.common.data;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.world.item.ItemStack;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.powerline.ACConductor;

/** Large Transformer, AC converter hatches and in-world AC cable: MV. */
public final class WFAcRecipes {

    private WFAcRecipes() {}

    public static void addRecipes(RecipeOutput provider) {
        var plate = new MaterialEntry(TagPrefix.plate, GTMaterials.Aluminium);
        var rubber = new MaterialEntry(TagPrefix.plate, GTMaterials.Rubber);
        var winding = new MaterialEntry(TagPrefix.cableGtQuadruple, GTMaterials.Copper);
        var lead = new MaterialEntry(TagPrefix.cableGtDouble, GTMaterials.Copper);
        ItemStack conductor = WFItems.AC_CONDUCTORS[ACConductor.GALVANIZED_STEEL.ordinal()].asStack();
        ItemStack insulator = WFItems.INSULATOR_PORCELAIN.asStack();

        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("power/ac/aluminium_sheet_casing"),
                WFBlocks.ALUMINIUM_SHEET_CASING.asStack(2), "PhP", "PFP", "PwP",
                'P', plate, 'F', new MaterialEntry(TagPrefix.frameGt, GTMaterials.Steel));
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("power/ac/large_transformer"),
                WFMachines.LARGE_TRANSFORMER.asStack(), "WCW", "PTP", "WCW",
                'W', winding, 'C', CustomTags.MV_CIRCUITS, 'P', plate,
                'T', GTMachines.TRANSFORMER[GTValues.MV].asStack());
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("power/ac/input_hatch"),
                WFMachines.AC_INPUT_HATCH.asStack(), "IGI", "CHC", " W ",
                'I', insulator, 'G', conductor, 'C', CustomTags.MV_CIRCUITS,
                'H', GTMachines.HULL[GTValues.MV].asStack(), 'W', lead);
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("power/ac/output_hatch"),
                WFMachines.AC_OUTPUT_HATCH.asStack(), " W ", "CHC", "IGI",
                'I', insulator, 'G', conductor, 'C', CustomTags.MV_CIRCUITS,
                'H', GTMachines.HULL[GTValues.MV].asStack(), 'W', lead);

        var pipes = WFBlocks.AC_PIPES;
        VanillaRecipeHelper.addShapelessRecipe(provider, WFCore.id("power/ac/" + pipes[0].getId().getPath()),
                pipes[0].asStack(), conductor, conductor, rubber);
        for (int i = 1; i < pipes.length; i++) {
            VanillaRecipeHelper.addShapelessRecipe(provider, WFCore.id("power/ac/" + pipes[i].getId().getPath()),
                    pipes[i].asStack(), pipes[i - 1].asStack(), pipes[i - 1].asStack());
        }
    }
}
