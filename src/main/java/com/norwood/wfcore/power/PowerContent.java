package com.norwood.wfcore.power;

import net.minecraft.data.recipes.RecipeOutput;

import com.norwood.wfcore.power.cable.CableLoss;
import com.norwood.wfcore.power.climate.ClimateSettings;
import com.norwood.wfcore.power.engine.EngineContent;
import com.norwood.wfcore.power.gas_turbine.GasTurbineContent;
import com.norwood.wfcore.power.greenhouse.GreenhouseContent;
import com.norwood.wfcore.power.grid.GridContent;
import com.norwood.wfcore.power.heat.HeatContent;
import com.norwood.wfcore.power.heat.StirlingContent;
import com.norwood.wfcore.power.rtg.RtgContent;
import com.norwood.wfcore.power.solaris.SolarisContent;
import com.norwood.wfcore.power.steam_main.SteamMainContent;
import com.norwood.wfcore.power.steam_turbine.SteamTurbineContent;
import com.norwood.wfcore.power.storage.StorageContent;
import com.norwood.wfcore.power.turbine.TurbineRotors;
import com.norwood.wfcore.screen.ScreenContent;

/** Generators that are not reactors, storage, and the control screens. */
public final class PowerContent {

    private PowerContent() {}

    public static void init() {
        CableLoss.init();
        ClimateSettings.init();
        HeatContent.init();
        EngineContent.init();
        TurbineRotors.init();
        SteamTurbineContent.init();
        GasTurbineContent.init();
        StorageContent.init();
        SteamMainContent.init();
        ScreenContent.init();
        GridContent.init();
        GreenhouseContent.init();
        RtgContent.init();
        SolarisContent.init();
    }

    public static void addRecipes(RecipeOutput provider) {
        HeatContent.addRecipes(provider);
        EngineContent.addRecipes(provider);
        TurbineRotors.addRecipes(provider);
        SteamTurbineContent.addRecipes(provider);
        GasTurbineContent.addRecipes(provider);
        StorageContent.addRecipes(provider);
        SteamMainContent.addRecipes(provider);
        ScreenContent.addRecipes(provider);
        GridContent.addRecipes(provider);
        GreenhouseContent.addRecipes(provider);
        RtgContent.addRecipes(provider);
        SolarisContent.addRecipes(provider);
    }

    /** Runs at common setup, after the reactors have applied the scripts' numbers. */
    public static void commonSetup() {
        EngineContent.commonSetup();
        TurbineRotors.commonSetup();
        StirlingContent.commonSetup();
        RtgContent.commonSetup();
    }
}
