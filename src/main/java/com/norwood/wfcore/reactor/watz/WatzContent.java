package com.norwood.wfcore.reactor.watz;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.fluids.FluidBuilder;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.multiblock.pattern.MultiblockPatternBuilder;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.data.recipe.CustomTags;

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorFuelItem;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.entry.ItemEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;

public final class WatzContent {

    public static final ReactorTuning TUNING = ReactorTuning.create("watz");

    static final ReactorTuning.Setting EU_PER_TU = TUNING.setting("eu_per_tu", 0.02);
    static final ReactorTuning.Setting COOLANT_DRAW = TUNING.setting("heat_share_to_coolant_per_tick", 0.2);
    static final ReactorTuning.Setting HEAT_LOSS = TUNING.setting("heat_share_lost_per_tick", 0.01);
    /** Per segment, TU. */
    static final ReactorTuning.Setting MAX_HEAT = TUNING.setting("max_segment_heat_tu", 9_600_000);
    static final ReactorTuning.Setting GRACE = TUNING.setting("ticks_over_max_heat", 200);
    static final ReactorTuning.Setting HEAT_WARNING = TUNING.setting("heat_warning_share", 0.7);
    static final ReactorTuning.Setting HEAT_ALARM = TUNING.setting("heat_alarm_share", 0.9);
    static final ReactorTuning.Setting NEIGHBOUR_FLUX = TUNING.setting("flux_share_from_each_neighbour", 0.3);
    static final ReactorTuning.Setting FLUX_RATE = TUNING.setting("flux_change_share_per_tick", 0.02);
    static final ReactorTuning.Setting MAX_SEGMENTS = TUNING.setting("max_segments", 8);
    static final ReactorTuning.Setting MUD_CAPACITY = TUNING.setting("mud_capacity_mb_per_segment", 16_000);
    static final ReactorTuning.Setting MUD_WARNING = TUNING.setting("mud_warning_share", 0.75);
    static final ReactorTuning.Setting FALL_TICKS = TUNING.setting("ticks_per_pellet_fall", 1);
    /** Of one segment; grows with the cube root of their number. */
    static final ReactorTuning.Setting BLAST_POWER = TUNING.setting("meltdown_blast_power", 10);
    static final ReactorTuning.Setting BLAST_RADIATION = TUNING.setting("meltdown_rad_per_segment", 20_000);
    static final ReactorTuning.Setting MUD_SPILL = TUNING.setting("meltdown_mud_sources_per_segment", 14);
    static final ReactorTuning.Setting DEPLETED_RAD = TUNING.setting("depleted_pellet_rad_per_second", 30);

    static final ReactorTuning.Column FUNCTION = TUNING.column("function", WatzSim.PASSIVE);
    static final ReactorTuning.Column PASSIVE = TUNING.column("passive_flux", 0);
    static final ReactorTuning.Column LEVEL = TUNING.column("flux_scale", 0);
    static final ReactorTuning.Column FALLOFF = TUNING.column("temperature_falloff", 0);
    static final ReactorTuning.Column ABSORPTION = TUNING.column("absorbed_flux_share", 0);
    static final ReactorTuning.Column HEAT = TUNING.column("heat_per_flux", 0);
    static final ReactorTuning.Column YIELD = TUNING.column("yield_flux", 500_000_000);
    static final ReactorTuning.Column MUD = TUNING.column("mud_per_flux", 0);
    static final ReactorTuning.Column RAD = TUNING.column("rad_per_second", 0);

    public static MaterialRegistryEntry MUD_MATERIAL;
    public static BlockEntry<Block> ELEMENT;
    public static BlockEntry<Block> COOLER;
    public static ItemEntry<Item> DEPLETED;
    static final List<PelletType> PELLETS = new ArrayList<>();
    public static MachineEntry<MultiblockMachineDefinition> WATZ;
    public static MachineEntry<MultiblockMachineDefinition> PUMP;

    record PelletType(ItemEntry<ReactorFuelItem> item, ReactorTuning.Fuel fuel, Supplier<MaterialRegistryEntry> material) {}

    private WatzContent() {}

    public static void init() {
        MUD_MATERIAL = WFCore.WF_MACHINES.material("watz_mud", b -> b
                .liquid(new FluidBuilder().temperature(400).block())
                .color(0x4A5A2A)
                .flags(MaterialFlags.DISABLE_DECOMPOSITION));
        ELEMENT = ReactorContent.casing("watz_element", "Watz Pellet Channel", "watz_element");
        COOLER = ReactorContent.casing("watz_cooler", "Watz Coolant Channel", "watz_cooler");
        DEPLETED = ReactorContent.solid("watz_pellet", "watz_pellet_depleted", "Depleted Watz Pellet", Item::new);

        pellet("uranium", "Uranium Watz Pellet", () -> GTMaterials.Uranium238, 5)
                .with(ABSORPTION, 0.03).with(HEAT, 2).with(MUD, 0.00005);
        pellet("enriched_naquadah", "Enriched Naquadah Watz Pellet", () -> GTMaterials.NaquadahEnriched, 4)
                .with(FUNCTION, WatzSim.LINEAR).with(PASSIVE, 2_000).with(LEVEL, 2).with(FALLOFF, 25)
                .with(HEAT, 20).with(MUD, 0.0001);
        pellet("naquadria", "Naquadria Watz Pellet", () -> GTMaterials.Naquadria, 20)
                .with(FUNCTION, WatzSim.LINEAR).with(PASSIVE, 2_500).with(LEVEL, 1.5).with(FALLOFF, 25)
                .with(HEAT, 30).with(MUD, 0.0001);
        pellet("plutonium", "Plutonium Watz Pellet", () -> GTMaterials.Plutonium239, 40)
                .with(FUNCTION, WatzSim.ROOT).with(LEVEL, 100).with(FALLOFF, 10).with(HEAT, 10).with(MUD, 0.000005);
        pellet("boron", "Boron Absorber Pellet", () -> GTMaterials.Boron, 0)
                .with(ABSORPTION, 0.04).with(HEAT, 2).with(MUD, 0.00005);
        pellet("lead", "Lead Absorber Pellet", () -> GTMaterials.Lead, 0)
                .with(ABSORPTION, 0.02).with(HEAT, 2).with(MUD, 0.00005);

        WATZ = machine("watz", "Watz Reactor Segment", WatzMachine::new, WatzMachine.SLICES, 4, pattern -> pattern
                .where('N', blocks(GTBlocks.CASING_TUNGSTENSTEEL_ROBUST.get())
                        .or(abilities(PartAbility.IMPORT_ITEMS).setMaxGlobalLimited(4, 1))
                        .or(abilities(PartAbility.EXPORT_ITEMS).setMaxGlobalLimited(4, 1))
                        .or(abilities(PartAbility.IMPORT_FLUIDS).setMaxGlobalLimited(8, 1))
                        .or(abilities(PartAbility.EXPORT_FLUIDS).setMaxGlobalLimited(8, 2))
                        .or(abilities(PartAbility.MAINTENANCE).setExactLimit(1)))
                .where('B', blocks(GTBlocks.CASING_TUNGSTENSTEEL_ROBUST.get()))
                .where('C', blocks(GTBlocks.CASING_TUNGSTENSTEEL_ROBUST.get()))
                .where('E', blocks(ELEMENT.get()))
                .where('K', blocks(COOLER.get())));
        PUMP = machine("watz_pump", "Watz Coolant Pump", WatzPumpMachine::new, WatzPumpMachine.SLICES, 2, pattern -> pattern
                .where('P', blocks(COOLER.get())));
    }

    private static MachineEntry<MultiblockMachineDefinition> machine(String id, String name,
                                                                      Function<BlockEntityCreationInfo, ReactorMachine> machine,
                                                                      String[][] slices, int tooltips,
                                                                      UnaryOperator<MultiblockPatternBuilder> cells) {
        Component[] lines = new Component[tooltips];
        for (int i = 0; i < tooltips; i++) lines[i] = Component.translatable("wfcore.reactor." + id + ".tooltip" + i);
        return WFCore.WF_MACHINES.multiblock(id, machine::apply)
                .langValue(name)
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(GTBlocks.CASING_TUNGSTENSTEEL_ROBUST)
                .tooltips(lines)
                .pattern(definition -> {
                    var pattern = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP,
                            RelativeDirection.RIGHT);
                    for (String[] slice : slices) {
                        pattern.slice(slice);
                    }
                    return cells.apply(pattern).where('S', controller(blocks(definition.getBlock()))).where(' ', any())
                            .build();
                })
                .workableCasingModel(GTCEu.id("block/casings/solid/machine_casing_robust_tungstensteel"),
                        WFCore.id("block/multiblock/watz"))
                .register();
    }

    private static ReactorTuning.Fuel pellet(String name, String lang, Supplier<MaterialRegistryEntry> material,
                                             double rad) {
        ItemEntry<ReactorFuelItem> item = ReactorContent.solid("watz_pellet", "watz_pellet_" + name, lang, ReactorFuelItem::new);
        ReactorTuning.Fuel fuel = TUNING.addFuel(WFCore.id("watz_pellet_" + name)).with(RAD, rad)
                .spent(WFCore.id("watz_pellet_depleted"));
        PELLETS.add(new PelletType(item, fuel, material));
        return fuel;
    }

    static void describe(ReactorTuning.Fuel fuel, WatzSim.Pellet pellet) {
        pellet.function = (int) fuel.get(FUNCTION);
        pellet.passive = fuel.get(PASSIVE);
        pellet.level = fuel.get(LEVEL);
        pellet.falloff = fuel.get(FALLOFF);
        pellet.absorption = fuel.get(ABSORPTION);
        pellet.heat = fuel.get(HEAT);
        pellet.yield = fuel.get(YIELD);
        pellet.mud = fuel.get(MUD);
    }

    public static void addRecipes(RecipeOutput provider) {
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/watz/element"))
                .inputItems(GTBlocks.CASING_TUNGSTENSTEEL_ROBUST.asStack())
                .inputItems(TagPrefix.dust, GTMaterials.Graphite, 4)
                .outputItems(ELEMENT.asStack())
                .duration(100).EUt(GTValues.VA[GTValues.EV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/watz/cooler"))
                .inputItems(GTBlocks.CASING_TUNGSTENSTEEL_ROBUST.asStack())
                .inputItems(TagPrefix.pipeNormalFluid, GTMaterials.TungstenSteel, 2)
                .outputItems(COOLER.asStack())
                .duration(100).EUt(GTValues.VA[GTValues.EV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/watz/controller"))
                .inputItems(GTBlocks.CASING_TUNGSTENSTEEL_ROBUST.asStack())
                .inputItems(CustomTags.IV_CIRCUITS, 2)
                .inputItems(COOLER.asStack())
                .inputItems(TagPrefix.plate, GTMaterials.TungstenSteel, 8)
                .outputItems(WATZ.asStack())
                .duration(600).EUt(GTValues.VA[GTValues.IV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/watz/pump"))
                .inputItems(GTBlocks.CASING_TUNGSTENSTEEL_ROBUST.asStack())
                .inputItems(CustomTags.IV_CIRCUITS, 2)
                .inputItems(GTItems.ELECTRIC_PUMP_IV.asStack(4))
                .inputItems(TagPrefix.pipeNormalFluid, GTMaterials.TungstenSteel, 4)
                .outputItems(PUMP.asStack())
                .duration(600).EUt(GTValues.VA[GTValues.IV]).save(provider);
        GTRecipeTypes.CENTRIFUGE_RECIPES.recipeBuilder(WFCore.id("reactor/watz/mud"))
                .inputFluids(MUD_MATERIAL.get().getFluid(16_000))
                .outputItems(TagPrefix.dustTiny, GTMaterials.Naquadah)
                .duration(400).EUt(GTValues.VA[GTValues.EV]).save(provider);
        for (PelletType type : PELLETS) {
            GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/watz/" + type.item().getId().getPath()))
                    .inputItems(TagPrefix.dust, type.material().get().get(), 4)
                    .inputItems(TagPrefix.dust, GTMaterials.Graphite, 2)
                    .outputItems(type.item().asStack())
                    .duration(200).EUt(GTValues.VA[GTValues.EV]).save(provider);
        }
    }

    public static void commonSetup() {
        for (PelletType type : PELLETS) {
            double rad = type.fuel().get(RAD);
            if (rad > 0) ReactorContent.radioactive(type.item().get(), rad);
        }
        ReactorContent.radioactive(DEPLETED.get(), DEPLETED_RAD.get());
    }
}
