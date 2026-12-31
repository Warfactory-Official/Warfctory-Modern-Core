package com.norwood.wfcore.common.data;

import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.BlastProperty.GasTier;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;

import net.minecraft.data.recipes.RecipeOutput;

import com.norwood.wfcore.WFCore;

import static com.gregtechceu.gtceu.api.GTValues.*;
import static com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags.*;
import static com.gregtechceu.gtceu.common.data.GTMaterials.*;

/** Armour and running gear. No chromium: MV-HV bottleneck. */
public final class WFVehicleAlloys {

    public static MaterialRegistryEntry RolledArmor;
    public static MaterialRegistryEntry HardArmor;
    public static MaterialRegistryEntry ManganeseSteel;
    public static MaterialRegistryEntry BoronCarbide;

    private WFVehicleAlloys() {}

    public static void init() {
        ManganeseSteel = WFGunAlloys.alloy("manganese_steel", 24, VA[LV], new Object[] { Steel, 7, Manganese, 1 }, b -> b
                .ingot(2).fluid()
                .color(0x6B5F58).secondaryColor(0x2B2523).iconSet(MaterialIconSet.METALLIC)
                .flags(GENERATE_PLATE, GENERATE_ROD, GENERATE_RING, GENERATE_BOLT_SCREW, GENERATE_GEAR, GENERATE_FRAME)
                .blast(p -> p.temp(1400, GasTier.LOW).blastStats(VA[MV], 300)));

        RolledArmor = WFGunAlloys.alloy("rolled_armor_steel", 25, VA[MV], new Object[] { Steel, 14, Manganese, 1, Nickel, 1 }, b -> b
                .ingot(3).fluid()
                .color(0x707A6E).secondaryColor(0x2C322B).iconSet(MaterialIconSet.DULL)
                .flags(GENERATE_PLATE, GENERATE_DENSE, GENERATE_ROD, GENERATE_FRAME)
                .blast(p -> p.temp(1600, GasTier.LOW).blastStats(VA[MV], 400)));

        // Quenched, not mixed.
        HardArmor = WFCore.WF_MACHINES.material("hard_armor_steel", b -> b
                .ingot(3)
                .color(0x4E565C).secondaryColor(0x1B1F23).iconSet(MaterialIconSet.METALLIC)
                .flags(GENERATE_PLATE, GENERATE_FRAME)
                .components(Steel, 14, Manganese, 1, Nickel, 1));

        // Pressed only.
        BoronCarbide = WFCore.WF_MACHINES.material("boron_carbide", b -> b
                .dust(4)
                .color(0x3A3D42).secondaryColor(0x15171A).iconSet(MaterialIconSet.DULL)
                .flags(GENERATE_PLATE, EXCLUDE_PLATE_COMPRESSOR_RECIPE)
                .components(Boron, 4, Carbon, 1));
    }

    public static void addRecipes(RecipeOutput provider) {
        GTRecipeTypes.CHEMICAL_BATH_RECIPES.recipeBuilder(WFCore.id("quench_hard_armor_steel"))
                .inputItems(TagPrefix.ingot, RolledArmor.get())
                .inputFluids(Lubricant, 50)
                .outputItems(TagPrefix.ingot, HardArmor.get())
                .duration(300).EUt(VA[HV]).save(provider);

        GTRecipeTypes.BLAST_RECIPES.recipeBuilder(WFCore.id("boron_carbide_dust"))
                .inputItems(TagPrefix.dust, Boron.get(), 4)
                .inputItems(TagPrefix.dust, Carbon.get(), 1)
                .outputItems(TagPrefix.dust, BoronCarbide.get(), 5)
                .blastFurnaceTemp(2300)
                .duration(1000).EUt(VA[HV]).save(provider);
    }
}
