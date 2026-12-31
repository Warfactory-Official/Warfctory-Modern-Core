package com.norwood.wfcore.reactor.research;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.PushReaction;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorFuelItem;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;

import java.util.ArrayList;
import java.util.List;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

public final class ResearchReactorContent {

    public static final ReactorTuning TUNING = ReactorTuning.create("research");
    static final ReactorTuning.Setting HEAT_PER_FLUX = TUNING.setting("celsius_per_flux_tick", 0.0049);
    static final ReactorTuning.Setting POOL_COOLING = TUNING.setting("pool_cooling_per_tick", 0.00875);
    /** Blocks of water touching it at which {@link #POOL_COOLING} holds; 14 can. */
    static final ReactorTuning.Setting FULL_COOLING_WATER = TUNING.setting("water_blocks_for_full_cooling", 8);
    static final ReactorTuning.Setting DRY_RADIATION = TUNING.setting("dry_core_rad_per_second", 40);
    static final ReactorTuning.Setting DRY_COOLING = TUNING.setting("dry_cooling_celsius_per_tick", 0.0196);
    static final ReactorTuning.Setting WARNING_TEMPERATURE = TUNING.setting("warning_temperature", 600);
    static final ReactorTuning.Setting MELTDOWN_TEMPERATURE = TUNING.setting("meltdown_temperature", 1_000);
    static final ReactorTuning.Setting EVAPORATION = TUNING.setting("evaporation_mb_per_tick", 0.05);
    static final ReactorTuning.Setting EVAPORATION_PER_FLUX = TUNING.setting("evaporation_mb_per_flux_tick", 0.002);
    static final ReactorTuning.Setting ROD_SPEED = TUNING.setting("rod_travel_per_tick", 0.04);
    static final ReactorTuning.Setting OVEREXPOSURE = TUNING.setting("overexposure_extra_dose", 0.25);
    static final ReactorTuning.Setting BLAST_POWER = TUNING.setting("meltdown_blast_power", 3);
    static final ReactorTuning.Setting RELEASE = TUNING.setting("meltdown_release_rad", 3_000);

    static final ReactorTuning.Column REACTION = TUNING.column("reaction", 1);
    static final ReactorTuning.Column REACTIVITY = TUNING.column("reactivity", 40);
    /** Flux a plate takes in (a passive one: gives out), summed per tick, before it is spent; 0 never wears. */
    static final ReactorTuning.Column LIFE = TUNING.column("life", 2_200_000);

    public static final ReactorTuning TARGETS = ReactorTuning.create("research_targets");
    /** Flux-seconds a target needs. */
    static final ReactorTuning.Column DOSE = TARGETS.column("dose", 150_000);
    /** Poison of a loaded target: flux passed is {@code 1 / (1 + sum)}. */
    static final ReactorTuning.Column ABSORPTION = TARGETS.column("absorption", 0.25);

    public static MachineEntry<MachineDefinition> RESEARCH_REACTOR;

    static BlockEntry<Block> CASING;
    static BlockEntry<ResearchReactorColumnBlock> COLUMN;
    static ItemEntry<ReactorFuelItem> PLATE_U235, PLATE_PU239, PLATE_MOX, PLATE_U233;
    public static ItemEntry<ReactorFuelItem> PLATE_SOURCE;
    public static ItemEntry<Item> PLATE_SPENT;
    static ItemEntry<Item> WASTE;

    private record Target(String key, ItemEntry<IsotopeTargetItem> target, ItemEntry<Item> isotope, double rad) {}

    private static final List<Target> ISOTOPES = new ArrayList<>();

    private ResearchReactorContent() {}

    public static void init() {
        CASING = ReactorContent.casing("research_reactor_casing", "Research Reactor Pool Lining", "research_casing");

        PLATE_U235 = plate("u235", "U-235 Plate Fuel", ResearchReactorSim.Reaction.SQUARE_ROOT, 40, 2_200_000);
        PLATE_PU239 = plate("pu239", "Pu-239 Plate Fuel", ResearchReactorSim.Reaction.NEGATIVE_QUADRATIC, 50, 2_000_000);
        PLATE_MOX = plate("mox", "MOX Plate Fuel", ResearchReactorSim.Reaction.LOGARITHM, 50, 2_400_000);
        PLATE_U233 = plate("u233", "U-233 Plate Fuel", ResearchReactorSim.Reaction.SQUARE_ROOT, 50, 2_200_000);
        PLATE_SOURCE = plate("source", "Neutron Source Plate", ResearchReactorSim.Reaction.PASSIVE, 30, 1_300_000);
        PLATE_SPENT = ReactorContent.solid("plate_fuel", "plate_fuel_spent", "Spent Plate Fuel", Item::new);
        WASTE = ReactorContent.solid("isotope_capsule", "isotope_waste", "Overexposed Capsule", Item::new);

        target("cobalt", "Cobalt", "cobalt_60", "Cobalt-60", 100_000, 0.3, 20);
        target("lithium", "Lithium", "tritium", "Tritium", 200_000, 0.35, 2);
        target("uranium", "Uranium-238", "plutonium_239", "Plutonium-239 Trace", 300_000, 0.25, 5);
        target("thorium", "Thorium", "uranium_233", "Uranium-233 Trace", 500_000, 0.25, 5);
        target("neptunium", "Neptunium", "plutonium_238", "Plutonium-238", 200_000, 0.25, 15);
        target("molybdenum", "Molybdenum", "technetium_99m", "Technetium-99m", 60_000, 0.15, 8);
        target("bismuth", "Bismuth", "polonium_210", "Polonium-210", 300_000, 0.2, 25);

        COLUMN = WF_MACHINES.block("research_reactor_column", ResearchReactorColumnBlock::new)
                .lang("Research Reactor")
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK).isValidSpawn((state, getter, pos, entity) -> false))
                .blockstate(NonNullBiConsumer.noop())
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH)
                .register();
        RESEARCH_REACTOR = WF_MACHINES.machine("research_reactor", ResearchReactorMachine::new)
                .block(ResearchReactorBlock::new)
                .properties(p -> p.noOcclusion().pushReaction(PushReaction.BLOCK))
                .build()
                .item().model(NonNullBiConsumer.noop()).build()
                .langValue("Research Reactor")
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .shape(Block.box(1, 0, 1, 15, 16, 15))
                .blockModel(NonNullBiConsumer.noop())
                .tooltips(Component.translatable("wfcore.reactor.research.tooltip0"),
                        Component.translatable("wfcore.reactor.research.tooltip1"),
                        Component.translatable("wfcore.reactor.research.tooltip2"),
                        Component.translatable("wfcore.reactor.research.tooltip3"))
                .register();
    }

    private static ItemEntry<ReactorFuelItem> plate(String key, String lang, ResearchReactorSim.Reaction reaction,
                                                    double reactivity, double life) {
        String id = "plate_fuel_" + key;
        TUNING.addFuel(WFCore.id(id)).with(REACTION, reaction.ordinal()).with(REACTIVITY, reactivity).with(LIFE, life)
                .spent(WFCore.id("plate_fuel_spent"));
        return ReactorContent.solid("plate_fuel", id, lang, ReactorFuelItem::new);
    }

    private static void target(String key, String lang, String product, String productLang, double dose,
                               double absorption, double rad) {
        String id = "isotope_target_" + key;
        TARGETS.addFuel(WFCore.id(id)).with(DOSE, dose).with(ABSORPTION, absorption)
                .spent(WFCore.id("isotope_" + product));
        ISOTOPES.add(new Target(key, ReactorContent.solid("isotope_capsule", id, lang + " Target Capsule", IsotopeTargetItem::new),
                ReactorContent.solid("isotope_capsule", "isotope_" + product, productLang + " Capsule", Item::new), rad));
    }

    public static void addRecipes(RecipeOutput provider) {
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/research/controller"),
                RESEARCH_REACTOR.asStack(), "LCL", "RHR", "LCL",
                'C', CustomTags.MV_CIRCUITS, 'H', GTMachines.HULL[GTValues.MV].asStack(),
                'R', new MaterialEntry(TagPrefix.rodLong, GTMaterials.Steel), 'L', CASING.asStack());
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/research/casing"),
                new ItemStack(CASING.get(), 4), "PSP", "SfS", "PSP",
                'S', net.minecraft.world.item.Items.SMOOTH_STONE,
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Steel));

        plateRecipe(provider, "source", PLATE_SOURCE, new MaterialEntry(TagPrefix.dust, GTMaterials.Beryllium),
                new MaterialEntry(TagPrefix.dust, GTMaterials.Uranium238));
        plateRecipe(provider, "u235", PLATE_U235, new MaterialEntry(TagPrefix.dust, GTMaterials.Uranium235),
                new MaterialEntry(TagPrefix.dust, GTMaterials.Uranium238));
        plateRecipe(provider, "pu239", PLATE_PU239, new MaterialEntry(TagPrefix.dust, GTMaterials.Plutonium239),
                new MaterialEntry(TagPrefix.dust, GTMaterials.Uranium238));
        plateRecipe(provider, "mox", PLATE_MOX, new MaterialEntry(TagPrefix.dust, GTMaterials.Plutonium239),
                new MaterialEntry(TagPrefix.dust, GTMaterials.Uranium235));
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/research/plate_u233"), PLATE_U233.asStack(),
                "PPP", "IDI", "PPP",
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Aluminium),
                'I', isotope("thorium"), 'D', new MaterialEntry(TagPrefix.dust, GTMaterials.Thorium));

        targetRecipe(provider, "cobalt", GTMaterials.Cobalt);
        targetRecipe(provider, "lithium", GTMaterials.Lithium);
        targetRecipe(provider, "uranium", GTMaterials.Uranium238);
        targetRecipe(provider, "thorium", GTMaterials.Thorium);
        targetRecipe(provider, "molybdenum", GTMaterials.Molybdenum);
        targetRecipe(provider, "bismuth", GTMaterials.Bismuth);

        GTRecipeTypes.CENTRIFUGE_RECIPES.recipeBuilder(WFCore.id("reactor/research/spent_plate"))
                .inputItems(PLATE_SPENT.get())
                .outputItems(TagPrefix.dust, GTMaterials.Aluminium, 4)
                .chancedOutput(target("neptunium").target().asStack(), 1500)
                .duration(400).EUt(GTValues.VA[GTValues.MV]).save(provider);
        extract(provider, "cobalt", GTMaterials.Cobalt);
        extract(provider, "uranium", GTMaterials.Plutonium239);
        GTRecipeTypes.CENTRIFUGE_RECIPES.recipeBuilder(WFCore.id("reactor/research/extract_tritium"))
                .inputItems(target("lithium").isotope().get())
                .outputFluids(GTMaterials.Tritium.getFluid(50))
                .duration(200).EUt(GTValues.VA[GTValues.MV]).save(provider);
    }

    private static Target target(String key) {
        return ISOTOPES.stream().filter(t -> t.key().equals(key)).findFirst().orElseThrow();
    }

    private static ItemStack isotope(String key) {
        return target(key).isotope().asStack();
    }

    private static void plateRecipe(RecipeOutput provider, String key, ItemEntry<ReactorFuelItem> plate,
                                    MaterialEntry first, MaterialEntry second) {
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/research/plate_" + key), plate.asStack(),
                "PPP", "ASB", "PPP",
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Aluminium),
                'S', new MaterialEntry(TagPrefix.plate, GTMaterials.Steel), 'A', first, 'B', second);
    }

    private static void targetRecipe(RecipeOutput provider, String key, MaterialRegistryEntry material) {
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/research/target_" + key))
                .inputItems(TagPrefix.dust, material)
                .inputItems(TagPrefix.plate, GTMaterials.Aluminium, 2)
                .outputItems(target(key).target().get())
                .duration(200).EUt(GTValues.VA[GTValues.MV]).save(provider);
    }

    private static void extract(RecipeOutput provider, String key, MaterialRegistryEntry material) {
        GTRecipeTypes.CENTRIFUGE_RECIPES.recipeBuilder(WFCore.id("reactor/research/extract_" + key))
                .inputItems(target(key).isotope().get())
                .outputItems(TagPrefix.dustTiny, material, 1)
                .duration(200).EUt(GTValues.VA[GTValues.MV]).save(provider);
    }

    public static void commonSetup() {
        ReactorContent.radioactive(PLATE_U235.get(), 2);
        ReactorContent.radioactive(PLATE_PU239.get(), 5);
        ReactorContent.radioactive(PLATE_MOX.get(), 5);
        ReactorContent.radioactive(PLATE_U233.get(), 4);
        ReactorContent.radioactive(PLATE_SOURCE.get(), 1);
        ReactorContent.radioactive(PLATE_SPENT.get(), 30);
        ReactorContent.radioactive(WASTE.get(), 25);
        ISOTOPES.forEach(t -> ReactorContent.radioactive(t.isotope().get(), t.rad()));
    }
}
