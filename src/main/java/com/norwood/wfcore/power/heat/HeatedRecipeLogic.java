package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.trait.recipe.RecipeLogic;
import com.gregtechceu.gtceu.api.recipe.ActionResult;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import java.util.ArrayList;
import java.util.List;

/** Turns heat into recipe steps. Too cold: slower, down to waiting. Too hot: part of the metal burns to slag. */
public class HeatedRecipeLogic extends RecipeLogic {

    interface Host {

        Hearth[] hearths();

        double heatPerStep();

        /** Steps per tick on {@code bed} at the right temperature. */
        double topSpeed(HeaterMachine bed);

        default void starts(GTRecipe recipe) {}

        void slag(ItemStack stack);
    }

    public static final int INGOT = 144;
    private static final int PATIENCE = 20;

    /** Paid for. */
    @SaveField
    private double steps;
    /** Steps of this batch times the share each lost. */
    @SaveField
    private double burnt;
    /** Metal lost and not yet taken off a batch, in millibuckets. */
    @SaveField
    private double owed;
    private int cold;

    private Host host() {
        return (Host) getMachine();
    }

    @Override
    public void setupRecipe(GTRecipe recipe) {
        super.setupRecipe(recipe);
        burnt = 0;
        if (lastRecipe != null) host().starts(recipe);
    }

    @Override
    public void handleRecipeWorking() {
        Host host = host();
        HeatRange range = HeatRange.of(lastRecipe);
        double got = 0;
        for (Hearth hearth : host.hearths()) {
            if (hearth.bed == null) continue;
            double paid = hearth.work(range, host.heatPerStep(), host.topSpeed(hearth.bed));
            got += paid;
            burnt += paid * range.loss(hearth.celsius());
        }
        steps += got;
        cold = got > 0 ? 0 : cold + 1;
        if (cold > PATIENCE) {
            setWaiting(BoilerDesk.label("alloyer.state." + PrimitiveAlloyerMachine.COLD));
            return;
        }
        while (steps >= 1 && progress < duration) {
            steps--;
            super.handleRecipeWorking();
            if (!isWorking()) break;
        }
        steps = Math.min(steps, 1);
    }

    /** Share of the running batch lost so far. */
    public double lost() {
        return progress <= 0 ? 0 : Math.min(HeatContent.MOST_SLAG.get(), burnt / progress);
    }

    @Override
    protected ActionResult handleRecipeIO(GTRecipe recipe, IO io) {
        return super.handleRecipeIO(io == IO.OUT ? oxidised(recipe) : recipe, io);
    }

    /** Millibuckets of metal in one piece of {@code form}, 0 for anything but ingots and blocks. */
    static int metalIn(TagPrefix form) {
        return form == TagPrefix.ingot.get() ? INGOT : form == TagPrefix.block.get() ? 9 * INGOT : 0;
    }

    private GTRecipe oxidised(GTRecipe recipe) {
        double share = Math.min(HeatContent.MOST_SLAG.get(), burnt / Math.max(1, duration));
        if (share <= 0) return recipe;
        for (Content content : recipe.getOutputContents(FluidRecipeCapability.CAP)) {
            SizedFluidIngredient metal = (SizedFluidIngredient) content.content();
            int lost = lose(recipe, share, INGOT, metal.amount() / INGOT) * INGOT;
            return lost == 0 ? recipe : without(recipe, FluidRecipeCapability.CAP, content, lost == metal.amount() ? null : new SizedFluidIngredient(metal.ingredient(), metal.amount() - lost));
        }
        for (Content content : recipe.getOutputContents(ItemRecipeCapability.CAP)) {
            SizedIngredient metal = (SizedIngredient) content.content();
            var entry = ChemicalHelper.getMaterialEntry(metal.getItems()[0].getItem());
            int each = metalIn(entry.tagPrefix());
            if (each == 0) continue;
            int lost = lose(recipe, share, each, metal.count());
            return lost == 0 ? recipe : without(recipe, ItemRecipeCapability.CAP, content, lost == metal.count() ? null : new SizedIngredient(metal.ingredient(), metal.count() - lost));
        }
        return recipe;
    }

    /** Whole pieces of {@code each} millibuckets to take off {@code count}; hands out their slag. */
    private int lose(GTRecipe recipe, double share, int each, int count) {
        owed += share * each * count;
        int pieces = Math.min(count, (int) (owed / each));
        owed -= (double) pieces * each;
        String slag = recipe.data.getString(HeatRange.SLAG);
        if (pieces > 0 && !slag.isEmpty()) host().slag(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(slag)), pieces * each / INGOT));
        return pieces;
    }

    private static GTRecipe without(GTRecipe recipe, RecipeCapability<?> kind, Content whole, Object rest) {
        List<Content> left = new ArrayList<>();
        for (Content content : recipe.getOutputContents(kind)) {
            if (content != whole) left.add(content);
            else if (rest != null) left.add(new Content(rest, content.chance(), content.maxChance()));
        }
        GTRecipe less = recipe.copy();
        less.outputs.put(kind, left);
        return less;
    }
}
