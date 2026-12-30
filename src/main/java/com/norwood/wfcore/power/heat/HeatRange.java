package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.gui.GTRecipeViewerWidget;

import net.minecraft.util.Mth;

import brachy.modularui.api.drawable.Text;
import org.jetbrains.annotations.Nullable;

import static com.norwood.wfcore.power.heat.HeatContent.*;

/** Temperatures in degrees Celsius a heated recipe wants, from its data {@code heat_from} and {@code heat_to}. */
public record HeatRange(int from, int to) {

    public static final String FROM = "heat_from", TO = "heat_to";
    /** Recipe data: id of the item that lost metal turns into, one per ingot. */
    public static final String SLAG = "slag";
    /** Of a recipe that does not care. */
    public static final HeatRange ANY = new HeatRange(0, 0);

    public static HeatRange of(@Nullable GTRecipe recipe) {
        return recipe == null || !recipe.data.contains(FROM) ? ANY : new HeatRange(recipe.data.getInt(FROM), recipe.data.getInt(TO));
    }

    /** Share of full speed, 0 to 1. */
    public double speed(double celsius) {
        return this == ANY ? 1 : Mth.clamp(1 - (from - celsius) / COLD_SPAN.get(), 0, 1);
    }

    /** Share of the metal that burns to slag. */
    public double loss(double celsius) {
        return this == ANY ? 0 : MOST_SLAG.get() * Mth.clamp((celsius - to) / HOT_SPAN.get(), 0, 1);
    }

    public static void describe(GTRecipe recipe, GTRecipeViewerWidget widget) {
        HeatRange range = of(recipe);
        if (range != ANY) widget.textComponents.child(Text.lang("wfcore.power.heat.recipe_range", range.from, range.to).asWidget());
    }
}
