package com.norwood.wfcore.reactor.rbmk;

import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.registry.registrate.entry.GTRecipeTypeEntry;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import brachy.modularui.api.drawable.Text;
import com.norwood.wfcore.reactor.ReactorHatches;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

/**
 * Recipes of the irradiation channel, {@code wfcore:rbmk_irradiation}: one item in, one item and one fluid out, recipe
 * data {@code flux} = neutrons it takes. All of them come from the pack.
 */
public final class Irradiation {

    public static final String FLUX = "flux";

    public static GTRecipeTypeEntry RECIPES;

    private Irradiation() {}

    static void init() {
        RECIPES = WF_MACHINES.recipeType("rbmk_irradiation", GTRecipeTypes.MULTIBLOCK)
                .setMaxIOSize(1, 1, 0, 1)
                .setIconSupplier(() -> RbmkContent.IRRADIATION_CHANNEL.asStack())
                .UI(ui -> ui.addRecipeUIModifier((recipe, widget) -> widget.textComponents.child(
                        Text.lang("wfcore.reactor.rbmk.irradiation", String.format("%,d", flux(recipe))).asWidget())))
                .register();
    }

    static int flux(GTRecipe recipe) {
        return recipe.data.contains(FLUX) ? recipe.data.getInt(FLUX) : RbmkContent.IRRADIATION_FLUX.asInt();
    }

    static List<GTRecipe> all(ServerLevel level) {
        return level.getRecipeManager().getAllRecipesFor(RECIPES.get()).stream().map(RecipeHolder::value).toList();
    }

    /** What {@code recipe} irradiates, taken from the input buses. */
    static ItemStack take(GTRecipe recipe, ReactorHatches hatches) {
        SizedIngredient wanted = input(recipe);
        return wanted == null ? ItemStack.EMPTY : hatches.take(wanted);
    }

    @Nullable
    static GTRecipe of(List<GTRecipe> recipes, ItemStack target) {
        for (GTRecipe recipe : recipes) {
            SizedIngredient wanted = input(recipe);
            if (wanted != null && wanted.test(target)) return recipe;
        }
        return null;
    }

    @Nullable
    private static SizedIngredient input(GTRecipe recipe) {
        List<Content> in = recipe.getInputContents(ItemRecipeCapability.CAP);
        return in.isEmpty() ? null : (SizedIngredient) in.getFirst().content();
    }

    /** Hands over the products, or nothing at all while one of them has no room. */
    static boolean finish(GTRecipe recipe, ReactorHatches hatches, RandomSource random) {
        List<Content> items = recipe.getOutputContents(ItemRecipeCapability.CAP), fluids = recipe.getOutputContents(FluidRecipeCapability.CAP);
        for (Content each : items) if (!hatches.fits(item(each))) return false;
        for (Content each : fluids) {
            FluidStack made = fluid(each);
            if (hatches.space(made.getFluid(), made.getAmount()) < made.getAmount()) return false;
        }
        for (Content each : items) if (comes(each, random)) hatches.give(item(each).copy());
        for (Content each : fluids) if (comes(each, random)) hatches.fill(fluid(each).getFluid(), fluid(each).getAmount());
        return true;
    }

    private static boolean comes(Content content, RandomSource random) {
        return !content.isChanced() || random.nextInt(content.maxChance()) < content.chance();
    }

    private static ItemStack item(Content content) {
        return ((SizedIngredient) content.content()).getItems()[0];
    }

    private static FluidStack fluid(Content content) {
        return ((SizedFluidIngredient) content.content()).getFluids()[0];
    }
}
