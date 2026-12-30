package com.norwood.wfcore.reactor.zirnox;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.multiblock.pattern.MultiblockPatternBuilder;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.data.recipe.CustomTags;

import com.tterrag.registrate.util.nullness.NonNullFunction;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.tterrag.registrate.util.entry.BlockEntityEntry;
import com.norwood.wfcore.reactor.zirnox.client.ZirnoxWreckRenderer;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.BlockItem;
import net.minecraft.core.registries.Registries;
import com.gregtechceu.gtceu.common.data.models.GTModels;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorFuelItem;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.norwood.wfcore.screen.ScreenPages;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.entry.ItemEntry;

import java.util.ArrayList;
import java.util.List;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

public final class ZirnoxContent {

    public static final ReactorTuning TUNING = ReactorTuning.create("zirnox");

    static final ReactorTuning.Setting MAX_HEAT = TUNING.setting("max_heat", 100_000);
    static final ReactorTuning.Setting MAX_PRESSURE = TUNING.setting("max_pressure", 100_000);
    static final ReactorTuning.Setting COLD_PRESSURE = TUNING.setting("full_charge_cold_pressure", 32_000);
    static final ReactorTuning.Setting TRANSFER_DIVISOR = TUNING.setting("transfer_divisor", 1_000_000);
    static final ReactorTuning.Setting STEAM_HEAT = TUNING.setting("min_steam_heat", 10_256);
    static final ReactorTuning.Setting IDLE_LOSS = TUNING.setting("idle_heat_loss", 10);
    static final ReactorTuning.Setting THERMAL_RATE = TUNING.setting("thermal_rate", 0.1);
    static final ReactorTuning.Setting EU_PER_HEAT = TUNING.setting("eu_per_heat", 0.5);
    static final ReactorTuning.Setting CO2_CAPACITY = TUNING.setting("co2_capacity_mb", 16_000);
    static final ReactorTuning.Setting CO2_DEFAULT = TUNING.setting("co2_default_target_mb", 14_000);
    static final ReactorTuning.Setting CO2_STEP = TUNING.setting("co2_target_step_mb", 1_000);
    static final ReactorTuning.Setting CO2_INTAKE = TUNING.setting("co2_intake_mb_per_tick", 100);
    static final ReactorTuning.Setting VENT = TUNING.setting("vent_mb", 1_000);
    static final ReactorTuning.Setting WARN = TUNING.setting("warning_fraction", 0.85);
    static final ReactorTuning.Setting HOLD = TUNING.setting("burst_alarm_ticks", 600);
    static final ReactorTuning.Setting BURST_POWER = TUNING.setting("burst_explosion_power", 12);
    static final ReactorTuning.Setting BURST_RAD = TUNING.setting("burst_radiation", 5_000);
    static final ReactorTuning.Setting OPEN_DOSE = TUNING.setting("open_cover_rad_per_reaction", 0.6);
    static final ReactorTuning.Setting DEBRIS = TUNING.setting("burst_debris_blocks", 30);
    static final ReactorTuning.Setting FRESH_DOSE = TUNING.setting("fresh_rod_rad_per_second", 2);
    static final ReactorTuning.Setting SPENT_DOSE = TUNING.setting("spent_rod_rad_per_second", 40);

    static final ReactorTuning.Column HEAT = TUNING.column("heat", 0);
    static final ReactorTuning.Column LIFE = TUNING.column("life", 100_000);
    static final ReactorTuning.Column BREEDER = TUNING.column("breeder", 0);

    public static MachineEntry<MultiblockMachineDefinition> ZIRNOX;
    static BlockEntry<Block> CASING;
    static BlockEntry<Block> GRAPHITE;
    static ItemEntry<Item> EMPTY_ROD;
    static ItemEntry<Item> U233;
    static BlockEntry<ZirnoxWreckBlock> WRECK;
    static BlockEntityEntry<ZirnoxWreckEntity> WRECK_ENTITY;
    static final List<ItemEntry<ReactorFuelItem>> FRESH = new ArrayList<>();
    static final List<ItemEntry<Item>> SPENT = new ArrayList<>();

    private ZirnoxContent() {}

    public static void init() {
        ZirnoxControls.registerCommon();
        ScreenPages.register(ZirnoxPage.ID, ZirnoxPage::buttons);
        CASING = ReactorContent.casing("zirnox_casing", "MAGNOX Casing", "zirnox_casing");
        GRAPHITE = ReactorContent.casing("zirnox_graphite", "MAGNOX Graphite Core", "zirnox_graphite");
        EMPTY_ROD = rod("empty", "Empty MAGNOX Rod", Item::new);

        fuel("natural_uranium", "Natural Uranium", 30, 375_000);
        fuel("uranium", "Uranium", 50, 300_000);
        fuel("u235", "Uranium 235", 85, 247_500);
        fuel("plutonium", "Plutonium", 65, 262_500);
        fuel("mox", "MOX", 75, 247_500);
        fuel("thorium", "Thorium Fuel", 40, 300_000);
        fuel("u233", "Uranium 233", 100, 225_000);
        U233 = ReactorContent.item("zirnox_u233", "Uranium 233 Billet", Item::new);

        breeder("th232", "Thorium 232", "thorium");
        SPENT.add(rod("tritium", "Tritium MAGNOX Rod", Item::new));
        breeder("lithium", "Lithium", "tritium");

        WRECK = WF_MACHINES.block("zirnox_wreck", ZirnoxWreckBlock::new)
                .lang("MAGNOX Wreck")
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.strength(20, 40).noOcclusion().sound(SoundType.METAL))
                .exBlockstate(GTModels.cubeAllModel(WFCore.id("block/reactor/zirnox_casing")))
                .blockEntity(ZirnoxWreckEntity::new)
                .renderer(() -> ZirnoxWreckRenderer::new)
                .build()
                .item(BlockItem::new)
                .build()
                .register();
        WRECK_ENTITY = BlockEntityEntry.cast(WRECK.getSibling(Registries.BLOCK_ENTITY_TYPE));

        ZIRNOX = WF_MACHINES.multiblock("zirnox", ZirnoxMachine::new)
                .langValue("MAGNOX")
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(() -> CASING.get())
                .tooltips(Component.translatable("wfcore.reactor.zirnox.tooltip0"),
                        Component.translatable("wfcore.reactor.zirnox.tooltip1"),
                        Component.translatable("wfcore.reactor.zirnox.tooltip2"),
                        Component.translatable("wfcore.reactor.zirnox.tooltip3"))
                .pattern(definition -> {
                    var pattern = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP,
                            RelativeDirection.RIGHT);
                    for (String[] slice : ZirnoxMachine.SLICES) {
                        pattern.slice(slice);
                    }
                    return pattern
                            .where('S', controller(blocks(definition.getBlock())))
                            .where('C', blocks(CASING.get())
                                    .or(abilities(PartAbility.IMPORT_FLUIDS).setMinGlobalLimited(1).setMaxGlobalLimited(4, 2))
                                    .or(abilities(PartAbility.EXPORT_FLUIDS).setMinGlobalLimited(1).setMaxGlobalLimited(4, 1))
                                    .or(abilities(PartAbility.MAINTENANCE).setMinGlobalLimited(1).setMaxGlobalLimited(1, 1)))
                            .where('F', blocks(CASING.get()))
                            .where('H', blocks(GRAPHITE.get()))
                            .where('X', blocks(CASING.get()))
                            .where('B', frames(GTMaterials.Steel))
                            .where('G', blocks(GTBlocks.CASING_GRATE.get()))
                            .where('P', blocks(GTBlocks.CASING_STEEL_PIPE.get()))
                            .where('W', blocks(WFBlocks.CONCRETE_BASE.get()))
                            .where(' ', any())
                            .build();
                })
                .workableCasingModel(WFCore.id("block/reactor/zirnox_casing"), WFCore.id("block/multiblock/zirnox"))
                .register();
    }

    private static <T extends Item> ItemEntry<T> rod(String key, String lang, NonNullFunction<Item.Properties, T> factory) {
        return ReactorContent.rod("zirnox_rod", "zirnox_rod_" + key, lang, factory);
    }

    private static void fuel(String key, String lang, double heat, double life) {
        FRESH.add(rod(key, lang + " MAGNOX Rod", ReactorFuelItem::new));
        SPENT.add(rod(key + "_depleted", "Depleted " + lang + " MAGNOX Rod", Item::new));
        TUNING.addFuel(WFCore.id("zirnox_rod_" + key)).with(HEAT, heat).with(LIFE, life)
                .spent(WFCore.id("zirnox_rod_" + key + "_depleted"));
    }

    private static void breeder(String key, String lang, String into) {
        FRESH.add(rod(key, lang + " MAGNOX Rod", ReactorFuelItem::new));
        TUNING.addFuel(WFCore.id("zirnox_rod_" + key)).with(HEAT, 0).with(LIFE, 20_000).with(BREEDER, 1)
                .spent(WFCore.id("zirnox_rod_" + into));
    }

    public static void addRecipes(RecipeOutput provider) {
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/zirnox/controller"))
                .inputItems(GTMachines.HULL[GTValues.HV].asStack())
                .inputItems(CustomTags.HV_CIRCUITS, 4)
                .inputItems(GTItems.ELECTRIC_PUMP_HV, 2)
                .inputItems(TagPrefix.plate, GTMaterials.StainlessSteel, 8)
                .outputItems(ZIRNOX.asStack())
                .duration(600).EUt(GTValues.VA[GTValues.HV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/zirnox/casing"))
                .circuitMeta(1)
                .inputItems(TagPrefix.plate, GTMaterials.StainlessSteel, 2)
                .inputItems(TagPrefix.plate, GTMaterials.Steel, 4)
                .outputItems(CASING.asStack(8))
                .duration(100).EUt(GTValues.VA[GTValues.HV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/zirnox/graphite"))
                .inputItems(TagPrefix.dust, GTMaterials.Graphite, 4)
                .inputItems(TagPrefix.plate, GTMaterials.Steel, 1)
                .outputItems(GRAPHITE.asStack(4))
                .duration(100).EUt(GTValues.VA[GTValues.HV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/zirnox/rod_empty"))
                .inputItems(TagPrefix.plate, GTMaterials.StainlessSteel, 2)
                .circuitMeta(8)
                .outputItems(EMPTY_ROD.asStack(2))
                .duration(100).EUt(GTValues.VA[GTValues.HV]).save(provider);

        rod(provider, 1, "natural_uranium", GTMaterials.Uranium238, 6, null, 0);
        rod(provider, 2, "uranium", GTMaterials.Uranium238, 5, GTMaterials.Uranium235, 1);
        rod(provider, 3, "u235", GTMaterials.Uranium235, 3, GTMaterials.Uranium238, 3);
        rod(provider, 4, "plutonium", GTMaterials.Plutonium239, 2, GTMaterials.Uranium238, 4);
        rod(provider, 5, "mox", GTMaterials.Plutonium239, 2, GTMaterials.Uranium235, 2);
        rod(provider, 6, "th232", GTMaterials.Thorium, 6, null, 0);
        rod(provider, 7, "lithium", GTMaterials.Lithium, 6, null, 0);

        reprocess(provider, "natural_uranium", GTMaterials.Uranium238, 4, GTMaterials.Plutonium239);
        reprocess(provider, "uranium", GTMaterials.Uranium238, 4, GTMaterials.Plutonium239);
        reprocess(provider, "u235", GTMaterials.Uranium238, 3, GTMaterials.Plutonium239);
        reprocess(provider, "plutonium", GTMaterials.Uranium238, 3, GTMaterials.Plutonium239);
        reprocess(provider, "mox", GTMaterials.Uranium238, 2, GTMaterials.Plutonium239);
        GTRecipeTypes.CENTRIFUGE_RECIPES.recipeBuilder(WFCore.id("reactor/zirnox/reprocess_thorium"))
                .inputItems(item("zirnox_rod_thorium_depleted"))
                .outputItems(EMPTY_ROD.asStack())
                .outputItems(TagPrefix.dust, GTMaterials.Thorium.get(), 3)
                .outputItems(U233.asStack())
                .duration(400).EUt(GTValues.VA[GTValues.HV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/zirnox/rod_u233"))
                .inputItems(EMPTY_ROD.asStack())
                .inputItems(U233.asStack(2))
                .outputItems(item("zirnox_rod_u233"))
                .duration(200).EUt(GTValues.VA[GTValues.HV]).save(provider);
        reprocess(provider, "u233", GTMaterials.Uranium238, 3, GTMaterials.Uranium235);

        GTRecipeTypes.CENTRIFUGE_RECIPES.recipeBuilder(WFCore.id("reactor/zirnox/tritium"))
                .inputItems(item("zirnox_rod_tritium"))
                .outputItems(EMPTY_ROD.asStack())
                .outputFluids(GTMaterials.Tritium.getFluid(2000))
                .duration(200).EUt(GTValues.VA[GTValues.HV]).save(provider);
    }

    private static Item item(String id) {
        for (ItemEntry<? extends Item> entry : FRESH) {
            if (entry.getId().getPath().equals(id)) return entry.get();
        }
        for (ItemEntry<? extends Item> entry : SPENT) {
            if (entry.getId().getPath().equals(id)) return entry.get();
        }
        throw new IllegalArgumentException(id);
    }

    private static void rod(RecipeOutput provider, int circuit, String key, MaterialRegistryEntry main, int count, MaterialRegistryEntry second, int more) {
        var recipe = GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/zirnox/rod_" + key))
                .inputItems(EMPTY_ROD.asStack())
                .circuitMeta(circuit);
        recipe.inputItems(TagPrefix.dust, main.get(), count);
        if (second != null) recipe.inputItems(TagPrefix.dust, second.get(), more);
        recipe.outputItems(item("zirnox_rod_" + key)).duration(200).EUt(GTValues.VA[GTValues.HV]).save(provider);
    }

    private static void reprocess(RecipeOutput provider, String key, MaterialRegistryEntry bulk, int count, MaterialRegistryEntry bred) {
        GTRecipeTypes.CENTRIFUGE_RECIPES.recipeBuilder(WFCore.id("reactor/zirnox/reprocess_" + key))
                .inputItems(item("zirnox_rod_" + key + "_depleted"))
                .outputItems(EMPTY_ROD.asStack())
                .outputItems(TagPrefix.dust, bulk.get(), count)
                .outputItems(TagPrefix.dust, bred.get(), 1)
                .chancedOutput(com.norwood.wfcore.power.rtg.RtgContent.STRONTIUM.asStack(), 2500)
                .duration(400).EUt(GTValues.VA[GTValues.HV]).save(provider);
    }

    public static void commonSetup() {
        ReactorContent.radioactive(U233.get(), SPENT_DOSE.get());
        for (ItemEntry<ReactorFuelItem> rod : FRESH) {
            ReactorContent.radioactive(rod.get(), FRESH_DOSE.get());
        }
        for (ItemEntry<Item> rod : SPENT) {
            ReactorContent.radioactive(rod.get(), SPENT_DOSE.get());
        }
    }
}
