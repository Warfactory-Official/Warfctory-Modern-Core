package com.norwood.wfcore.reactor;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

import com.norwood.wfcore.WFCore;

import java.util.function.Supplier;

/** Pressure grades of steam. Expanding one grade keeps 3/4 of the energy in three times the volume of the grade below. */
public enum SteamGrade {

    LOW(0.5, () -> GTMaterials.Steam.getFluid()),
    HIGH_PRESSURE(2, () -> ReactorMaterials.HighPressureSteam.get().getFluid()),
    SUPERHEATED(8, () -> ReactorMaterials.SuperheatedSteam.get().getFluid()),
    SUPERCRITICAL(32, () -> ReactorMaterials.SupercriticalSteam.get().getFluid());

    /** Energy one millibucket of boiled water carries, whatever the grade. */
    public static final double EU_PER_WATER_MB = 80;

    public final double euPerMb;
    private final Supplier<Fluid> fluid;

    SteamGrade(double euPerMb, Supplier<Fluid> fluid) {
        this.euPerMb = euPerMb;
        this.fluid = fluid;
    }

    public Fluid fluid() {
        return fluid.get();
    }

    public FluidStack stack(int amount) {
        return new FluidStack(fluid(), amount);
    }

    static void addRecipes(RecipeOutput provider) {
        for (int i = 1; i < values().length; i++) {
            SteamGrade in = values()[i], out = values()[i - 1];
            int amount = (int) (1280 / in.euPerMb);
            GTRecipeTypes.STEAM_TURBINE_FUELS.recipeBuilder(WFCore.id(in.name().toLowerCase(java.util.Locale.ROOT)))
                    .inputFluids(in.stack(amount))
                    .outputFluids(out.stack(amount * 3))
                    .duration(10)
                    .EUt(-GTValues.V[GTValues.LV])
                    .save(provider);
        }
    }
}
