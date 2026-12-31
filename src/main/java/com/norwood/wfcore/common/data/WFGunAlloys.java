package com.norwood.wfcore.common.data;

import com.gregtechceu.gtceu.api.data.chemical.material.MaterialBuilder;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.BlastProperty.GasTier;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.gregtechceu.gtceu.api.registry.registrate.entry.TagPrefixEntry;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.data.recipe.builder.GTRecipeBuilder;

import net.minecraft.data.recipes.RecipeOutput;

import com.norwood.wfcore.WFCore;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import static com.gregtechceu.gtceu.api.GTValues.*;
import static com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags.*;
import static com.gregtechceu.gtceu.common.data.GTMaterials.*;

/** Weapon-manufacturing alloys. Blast alloys get ABS + EBF from GT; mixer recipes from {@link #addRecipes}. */
public final class WFGunAlloys {

    public static MaterialRegistryEntry GildingMetal;
    public static MaterialRegistryEntry Zamak;
    public static MaterialRegistryEntry Bimetal;
    public static MaterialRegistryEntry ChromeSiliconSteel;
    public static MaterialRegistryEntry Chromoly;
    public static MaterialRegistryEntry Aluminium7075;
    public static MaterialRegistryEntry GlassFilledNylon;
    public static MaterialRegistryEntry CmvSteel;
    public static MaterialRegistryEntry Carpenter158;
    public static MaterialRegistryEntry Stainless416R;
    public static MaterialRegistryEntry Ti6Al4V;
    public static MaterialRegistryEntry Inconel718;
    public static MaterialRegistryEntry TungstenHeavyAlloy;
    public static MaterialRegistryEntry Staballoy;

    /** Mixer circuit unique per alloy: Steel+Cr+V(+Mo) overlaps vanadium steel's inputs. */
    private record Mix(MaterialRegistryEntry out, int circuit, int eut, Object[] components) {}

    private static final List<Mix> MIXES = new ArrayList<>();

    private WFGunAlloys() {}

    public static void init() {
        GildingMetal = alloy("gilding_metal", 11, VA[ULV], new Object[] { Copper, 9, Zinc, 1 }, b -> b
                .ingot(1).liquid(1300)
                .color(0xD08A4A).secondaryColor(0x7A4520).iconSet(MaterialIconSet.SHINY)
                .flags(GENERATE_PLATE, GENERATE_FOIL, GENERATE_ROD));

        Zamak = alloy("zamak", 12, VA[ULV], new Object[] { Zinc, 8, Aluminium, 1 }, b -> b
                .ingot(1).liquid(700)
                .color(0xB4BCC0).secondaryColor(0x5C6266).iconSet(MaterialIconSet.DULL)
                .flags(GENERATE_PLATE, GENERATE_ROD));

        // Clad, not mixed: forming press only.
        Bimetal = WFCore.WF_MACHINES.material("bimetal", b -> b
                .ingot(2)
                .color(0xB07A4A).secondaryColor(0x4A4A50).iconSet(MaterialIconSet.METALLIC)
                .flags(GENERATE_PLATE, GENERATE_FOIL, DISABLE_DECOMPOSITION)
                .components(Steel, 3, GildingMetal, 1));

        ChromeSiliconSteel = alloy("chrome_silicon_steel", 13, VA[LV], new Object[] { Steel, 8, Chromium, 1, Silicon, 1 },
                b -> b.ingot(2).liquid(1800)
                        .color(0x6E747A).secondaryColor(0x2A2E33).iconSet(MaterialIconSet.METALLIC)
                        .flags(GENERATE_PLATE, GENERATE_ROD, GENERATE_LONG_ROD, GENERATE_SPRING));

        Chromoly = alloy("chromoly", 14, VA[MV], new Object[] { Steel, 8, Chromium, 1, Molybdenum, 1 }, b -> b
                .ingot(3).fluid()
                .color(0x7C8590).secondaryColor(0x30363D).iconSet(MaterialIconSet.METALLIC)
                .flags(GENERATE_PLATE, GENERATE_ROD, GENERATE_LONG_ROD, GENERATE_BOLT_SCREW)
                .blast(p -> p.temp(1400, GasTier.LOW).blastStats(VA[MV], 800)));

        Aluminium7075 = alloy("aluminium_7075", 15, VA[MV],
                new Object[] { Aluminium, 12, Zinc, 2, Magnesium, 1, Copper, 1 }, b -> b
                        .ingot(2).fluid()
                        .color(0xA9B6C2).secondaryColor(0x4E5A66).iconSet(MaterialIconSet.METALLIC)
                        .flags(GENERATE_PLATE, GENERATE_ROD, GENERATE_FOIL)
                        .blast(p -> p.temp(1700, GasTier.LOW).blastStats(VA[MV], 900)));

        GlassFilledNylon = alloy("glass_filled_nylon", 16, VA[MV], new Object[] { Polycaprolactam, 7, Glass, 3 },
                b -> b.polymer(1).liquid(520)
                        .color(0x34352E).secondaryColor(0x1C1D19)
                        .flags(GENERATE_PLATE, DISABLE_DECOMPOSITION));

        CmvSteel = alloy("cmv_steel", 17, VA[HV],
                new Object[] { Steel, 8, Chromium, 1, Molybdenum, 1, Vanadium, 1 }, b -> b
                        .ingot(3).fluid()
                        .color(0x5E6470).secondaryColor(0x24262E).iconSet(MaterialIconSet.METALLIC)
                        .flags(GENERATE_PLATE, GENERATE_ROD, GENERATE_LONG_ROD)
                        .blast(p -> p.temp(1800, GasTier.LOW).blastStats(VA[HV], 1000)));

        Carpenter158 = alloy("carpenter_158", 18, VA[HV],
                new Object[] { Steel, 8, Nickel, 2, Chromium, 1, Molybdenum, 1 }, b -> b
                        .ingot(3).fluid()
                        .color(0x8A8C84).secondaryColor(0x34352F).iconSet(MaterialIconSet.METALLIC)
                        .flags(GENERATE_PLATE, GENERATE_ROD, GENERATE_LONG_ROD)
                        .blast(p -> p.temp(1700, GasTier.LOW).blastStats(VA[HV], 1000)));

        Stainless416R = alloy("stainless_416r", 19, VA[HV], new Object[] { StainlessSteel, 8, Sulfur, 1 }, b -> b
                .ingot(3).fluid()
                .color(0xD6D8E0).secondaryColor(0x3A3C44).iconSet(MaterialIconSet.SHINY)
                .flags(GENERATE_PLATE, GENERATE_ROD, GENERATE_LONG_ROD)
                .blast(p -> p.temp(1700, GasTier.LOW).blastStats(VA[HV], 1000)));

        Ti6Al4V = alloy("ti_6al_4v", 20, VA[EV], new Object[] { Titanium, 8, Aluminium, 1, Vanadium, 1 }, b -> b
                .ingot(4).fluid()
                .color(0xC9B8D6).secondaryColor(0x4F4558).iconSet(MaterialIconSet.METALLIC)
                .flags(GENERATE_PLATE, GENERATE_ROD, GENERATE_FOIL, GENERATE_FRAME)
                .blast(p -> p.temp(2200, GasTier.MID).blastStats(VA[EV], 1000)));

        Inconel718 = alloy("inconel_718", 21, VA[EV],
                new Object[] { Nickel, 5, Chromium, 2, Iron, 2, Niobium, 1, Molybdenum, 1 }, b -> b
                        .ingot(4).fluid()
                        .color(0x9FA58C).secondaryColor(0x3E4234).iconSet(MaterialIconSet.METALLIC)
                        .flags(GENERATE_PLATE, GENERATE_ROD)
                        .blast(p -> p.temp(2600, GasTier.MID).blastStats(VA[EV], 1200)));

        TungstenHeavyAlloy = alloy("tungsten_heavy_alloy", 22, VA[EV], new Object[] { Tungsten, 8, Nickel, 1, Iron, 1 },
                b -> b.ingot(4).fluid()
                        .color(0x4A4F5C).secondaryColor(0x1C1E24).iconSet(MaterialIconSet.METALLIC)
                        .flags(GENERATE_PLATE, GENERATE_ROD, GENERATE_LONG_ROD, GENERATE_ROUND)
                        .blast(p -> p.temp(3000, GasTier.MID).blastStats(VA[EV], 1200)));

        Staballoy = alloy("staballoy", 23, VA[EV], new Object[] { Uranium238, 16, Titanium, 1 }, b -> b
                .ingot(4).fluid()
                .color(0x3F5A3A).secondaryColor(0x1E2A1C).iconSet(MaterialIconSet.RADIOACTIVE)
                .flags(GENERATE_PLATE, GENERATE_ROD, GENERATE_LONG_ROD)
                .radioactiveHazard(1)
                .blast(p -> p.temp(3500, GasTier.HIGH).blastStats(VA[IV], 1200)));
    }

    static MaterialRegistryEntry alloy(String id, int circuit, int mixerEut, Object[] components,
                                               UnaryOperator<MaterialBuilder> props) {
        MaterialRegistryEntry m = WFCore.WF_MACHINES.material(id, b -> props.apply(b).components(components));
        MIXES.add(new Mix(m, circuit, mixerEut, components));
        return m;
    }

    public static void addRecipes(RecipeOutput provider) {
        for (Mix mix : MIXES) {
            GTRecipeBuilder r = GTRecipeTypes.MIXER_RECIPES.recipeBuilder(WFCore.id(mix.out().getName() + "_dust"));
            int total = 0;
            for (int i = 0; i < mix.components().length; i += 2) {
                int n = (Integer) mix.components()[i + 1];
                r.inputItems(TagPrefix.dust, ((MaterialRegistryEntry) mix.components()[i]).get(), n);
                total += n;
            }
            r.circuitMeta(mix.circuit()).outputItems(TagPrefix.dust, mix.out().get(), total)
                    .duration(50 * total).EUt(mix.eut()).save(provider);
        }

        // Cu+Zn => GT lookup collides with brass (keyed on ingredients, not counts). 4 Brass = 3 Cu + 1 Zn.
        alloySmelt(provider, Copper, 6, Brass, 4, GildingMetal);
        alloySmelt(provider, Zinc, 8, Aluminium, 1, Zamak);

        GTRecipeTypes.FORMING_PRESS_RECIPES.recipeBuilder(WFCore.id("bimetal_plate"))
                .inputItems(TagPrefix.plate, Steel.get(), 3)
                .inputItems(TagPrefix.foil, GildingMetal.get(), 4)
                .outputItems(TagPrefix.plate, Bimetal.get(), 4)
                .duration(200).EUt(VA[LV]).save(provider);
    }

    /** Aluminium ingot needs the EBF; dust route keeps Zamak pre-EBF. */
    private static void alloySmelt(RecipeOutput provider, MaterialRegistryEntry a, int na, MaterialRegistryEntry b,
                                   int nb, MaterialRegistryEntry out) {
        int total = na + nb;
        for (TagPrefixEntry pa : new TagPrefixEntry[] { TagPrefix.dust, TagPrefix.ingot }) {
            for (TagPrefixEntry pb : new TagPrefixEntry[] { TagPrefix.dust, TagPrefix.ingot }) {
                GTRecipeTypes.ALLOY_SMELTER_RECIPES.recipeBuilder(WFCore.id(
                        out.getName() + "_from_" + pa.name + "_" + pb.name))
                        .inputItems(pa, a.get(), na).inputItems(pb, b.get(), nb)
                        .outputItems(TagPrefix.ingot, out.get(), total)
                        .duration(50 * total).EUt(16).save(provider);
            }
        }
    }
}
