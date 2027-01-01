package com.norwood.wfcore;

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.resources.ResourceLocation;

import com.gregtechceu.gtceu.api.addon.GTAddon;
import com.gregtechceu.gtceu.api.addon.IGTAddon;
import com.gregtechceu.gtceu.api.registry.registrate.GTRegistrate;

import com.norwood.wfcore.air.AirContent;
import com.norwood.wfcore.common.data.VehicleFactoryRecipes;
import com.norwood.wfcore.common.data.WFAcRecipes;
import com.norwood.wfcore.common.data.WFGunAlloys;
import com.norwood.wfcore.common.data.WFRecipeTypes;
import com.norwood.wfcore.common.data.WFVehicleAlloys;
import com.norwood.wfcore.power.PowerContent;
import com.norwood.wfcore.glyphid.GlyphidContent;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.wood.PyrolyseCharcoal;
import com.norwood.wfcore.wood.WoodRecipes;

import java.util.function.Consumer;

/** {@link GTAddon} value must equal the {@code @Mod} id: {@code AddonFinder} matches it to the mod file. */
@SuppressWarnings("unused")
@GTAddon(WFCore.MOD_ID)
public class WfCoreAddon implements IGTAddon {

    @Override
    public GTRegistrate getRegistrate() {
        return WFCore.WF_MACHINES;
    }

    @Override
    public void addRecipes(RecipeOutput provider) {
        VehicleFactoryRecipes.addDefaultRecipes(provider);
        WFRecipeTypes.addDefaultRecipes(provider);
        WFGunAlloys.addRecipes(provider);
        WFVehicleAlloys.addRecipes(provider);
        ReactorContent.addRecipes(provider);
        PowerContent.addRecipes(provider);
        GlyphidContent.addRecipes(provider);
        AirContent.addRecipes(provider);
        WFAcRecipes.addRecipes(provider);
        WoodRecipes.addRecipes(provider);
    }

    @Override
    public void removeRecipes(Consumer<ResourceLocation> consumer) {
        PyrolyseCharcoal.removeRecipes(consumer);
    }
}
