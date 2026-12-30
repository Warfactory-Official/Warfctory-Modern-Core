package com.norwood.wfcore.power.solaris;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.trait.recipe.RecipeLogic;
import com.gregtechceu.gtceu.api.recipe.ActionResult;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;

import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.common.crafting.SizedIngredient;

import java.util.ArrayList;
import java.util.List;

/** Runs as fast as the light carries the batch; too much light burns part of its metal to dust. */
class SolarisLogic extends RecipeLogic {

    /** Light the batch got beyond the steps it made. */
    @SaveField
    private double ahead;
    /** Steps of this batch times the share each lost. */
    @SaveField
    private double burnt;
    /** Metal lost and not yet taken off a batch, in ingots. */
    @SaveField
    private double owed;

    private SolarisMachine furnace() {
        return (SolarisMachine) getMachine();
    }

    @Override
    public void setupRecipe(GTRecipe recipe) {
        super.setupRecipe(recipe);
        burnt = 0;
    }

    @Override
    public void handleRecipeWorking() {
        ahead += Math.min(1, furnace().runs() / Math.max(1, lastRecipe.parallels));
        if (ahead < 1) return;
        ahead--;
        int before = progress;
        super.handleRecipeWorking();
        burnt += (progress - before) * furnace().loss();
    }

    /** Share of the running batch lost so far. */
    double lost() {
        return progress <= 0 ? 0 : burnt / progress;
    }

    @Override
    protected ActionResult handleRecipeIO(GTRecipe recipe, IO io) {
        return super.handleRecipeIO(io == IO.OUT && burnt > 0 ? scorched(recipe) : recipe, io);
    }

    private static int ingots(TagPrefix form) {
        return form == TagPrefix.ingot.get() || form == TagPrefix.ingotHot.get() ? 1 : form == TagPrefix.block.get() ? 9 : 0;
    }

    private GTRecipe scorched(GTRecipe recipe) {
        double share = burnt / Math.max(1, duration);
        List<Content> outputs = new ArrayList<>();
        for (Content content : recipe.getOutputContents(ItemRecipeCapability.CAP)) {
            SizedIngredient item = (SizedIngredient) content.content();
            MaterialEntry entry = ChemicalHelper.getMaterialEntry(item.getItems()[0].getItem());
            int each = ingots(entry.tagPrefix());
            if (each > 0) owed += share * each * item.count();
            int lost = each == 0 ? 0 : Math.min(item.count(), (int) (owed / each));
            owed -= lost * each;
            if (lost < item.count()) outputs.add(lost == 0 ? content : new Content(new SizedIngredient(item.ingredient(), item.count() - lost), content.chance(), content.maxChance()));
            ItemStack ash = lost == 0 ? ItemStack.EMPTY : ChemicalHelper.get(TagPrefix.dustSmall, entry.material(), 2 * lost * each);
            if (!ash.isEmpty()) outputs.add(new Content(SizedIngredient.of(ash.getItem(), ash.getCount()), content.chance(), content.maxChance()));
        }
        GTRecipe less = recipe.copy();
        less.outputs.put(ItemRecipeCapability.CAP, outputs);
        return less;
    }
}
