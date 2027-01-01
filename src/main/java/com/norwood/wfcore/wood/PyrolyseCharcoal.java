package com.norwood.wfcore.wood;

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.neoforged.neoforge.common.crafting.DifferenceIngredient;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.lookup.ingredient.MapIngredientTypeManager;
import com.gregtechceu.gtceu.api.recipe.lookup.ingredient.item.CustomItemMapIngredient;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;

import com.norwood.wfcore.WFCore;

import java.util.Locale;
import java.util.function.Consumer;

/** GregTech's charcoal log pyrolysis, split by {@link WoodTier}. */
public final class PyrolyseCharcoal {

    private enum Byproduct {
        CHARCOAL_BYPRODUCTS("log_to_charcoal_byproducts", 4, true, 320, 96),
        WOOD_TAR("log_to_wood_tar", 9, false, 640, 64),
        WOOD_TAR_NITROGEN("log_to_wood_tar_nitrogen", 10, true, 320, 96),
        WOOD_GAS("log_to_wood_gas", 5, false, 640, 64),
        WOOD_GAS_NITROGEN("log_to_wood_gas_nitrogen", 6, true, 320, 96),
        WOOD_VINEGAR("log_to_wood_vinegar", 7, false, 640, 64),
        WOOD_VINEGAR_NITROGEN("log_to_wood_vinegar_nitrogen", 8, true, 320, 96),
        CREOSOTE("log_to_creosote", 1, false, 640, 64),
        CREOSOTE_NITROGEN("log_to_creosote_nitrogen", 2, true, 320, 96),
        COAL_GAS("log_to_coal_gas", 20, false, 640, 64);

        private final String recipe;
        private final int circuit;
        private final boolean nitrogen;
        private final int duration;
        private final int eut;

        Byproduct(String recipe, int circuit, boolean nitrogen, int duration, int eut) {
            this.recipe = recipe;
            this.circuit = circuit;
            this.nitrogen = nitrogen;
            this.duration = duration;
            this.eut = eut;
        }
    }

    private PyrolyseCharcoal() {}

    /** GregTech's recipe lookup has no entry for difference ingredients: without one they never match. */
    public static void registerLookup() {
        MapIngredientTypeManager.registerMapIngredient(DifferenceIngredient.class,
                difference -> CustomItemMapIngredient.from(difference.toVanilla()));
    }

    public static void removeRecipes(Consumer<ResourceLocation> consumer) {
        for (Byproduct byproduct : Byproduct.values()) {
            consumer.accept(GTCEu.id("pyrolyse_oven/" + byproduct.recipe));
        }
    }

    public static void addRecipes(RecipeOutput provider) {
        Ingredient light = Ingredient.of(WoodTier.LIGHT_ITEMS);
        Ingredient dense = Ingredient.of(WoodTier.DENSE_ITEMS);
        Ingredient medium = DifferenceIngredient.of(Ingredient.of(ItemTags.LOGS_THAT_BURN),
                CompoundIngredient.of(light, dense));
        for (Byproduct byproduct : Byproduct.values()) {
            add(provider, byproduct, WoodTier.LIGHT, light);
            add(provider, byproduct, WoodTier.MEDIUM, medium);
            add(provider, byproduct, WoodTier.DENSE, dense);
        }
    }

    private static void add(RecipeOutput provider, Byproduct byproduct, WoodTier tier, Ingredient logs) {
        var builder = GTRecipeTypes.PYROLYSE_RECIPES
                .recipeBuilder(WFCore.id(byproduct.recipe + "_" + tier.name().toLowerCase(Locale.ROOT)))
                .circuitMeta(byproduct.circuit)
                .inputItems(logs, 16)
                .outputItems(Items.CHARCOAL, tier.charcoal)
                .duration(byproduct.duration)
                .EUt(byproduct.eut);
        if (byproduct == Byproduct.COAL_GAS) {
            builder.inputFluids(GTMaterials.Steam.get().getFluid(1000));
        } else if (byproduct.nitrogen) {
            builder.inputFluids(GTMaterials.Nitrogen.get().getFluid(1000));
        }
        switch (byproduct) {
            case CHARCOAL_BYPRODUCTS -> builder.outputFluids(GTMaterials.CharcoalByproducts.get().getFluid(4000));
            case WOOD_TAR, WOOD_TAR_NITROGEN -> builder.outputFluids(GTMaterials.WoodTar.get().getFluid(1500));
            case WOOD_GAS, WOOD_GAS_NITROGEN -> builder.outputFluids(GTMaterials.WoodGas.get().getFluid(1500));
            case WOOD_VINEGAR, WOOD_VINEGAR_NITROGEN ->
                    builder.outputFluids(GTMaterials.WoodVinegar.get().getFluid(3000));
            case CREOSOTE, CREOSOTE_NITROGEN -> builder.outputFluids(GTMaterials.Creosote.get().getFluid(4000));
            case COAL_GAS -> builder.outputFluids(GTMaterials.CoalGas.get().getFluid(2000));
        }
        builder.save(provider);
    }
}
