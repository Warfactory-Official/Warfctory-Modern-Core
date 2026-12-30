package com.norwood.wfcore.reactor.pwr;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.multiblock.pattern.IBlockPattern;
import com.gregtechceu.gtceu.api.multiblock.pattern.MultiblockPatternBuilder;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.common.data.machines.GTMultiMachines;
import com.gregtechceu.gtceu.data.recipe.CustomTags;

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorFuelItem;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.entry.ItemEntry;

import java.util.ArrayList;
import java.util.List;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

public final class PwrContent {

    static final ReactorTuning TUNING = ReactorTuning.create("pwr");

    static final ReactorTuning.Setting ROD_SPEED = TUNING.setting("rod_percent_per_tick", 1);
    static final ReactorTuning.Setting FUEL_PER_CONTROL = TUNING.setting("fuel_channels_per_control_channel", 4);
    static final ReactorTuning.Setting SOURCE_FLUX = TUNING.setting("flux_per_source", 20);
    static final ReactorTuning.Setting EU_PER_HEAT = TUNING.setting("eu_per_fuel_heat", 0.01);
    /** Heat capacities, cooling and sinks are for a 7 x 5 x 5 core. Capacity goes with (cells / 175) ^ this. */
    static final ReactorTuning.Setting CAPACITY_EXPONENT = TUNING.setting("heat_capacity_size_exponent", 2.0 / 3);
    /** Cooling share goes with (cells / 175) ^ -this. */
    static final ReactorTuning.Setting COOLING_EXPONENT = TUNING.setting("cooling_size_exponent", 0.9);
    static final ReactorTuning.Setting CORE_CAPACITY = TUNING.setting("core_heat_capacity", 12_000_000);
    static final ReactorTuning.Setting HULL_CAPACITY = TUNING.setting("hull_heat_capacity", 18_000_000);
    static final ReactorTuning.Setting SINK_CAPACITY = TUNING.setting("capacity_share_per_heat_sink", 0.05);
    static final ReactorTuning.Setting MAX_SINKS = TUNING.setting("max_heat_sinks", 80);
    static final ReactorTuning.Setting CHANNEL_COOLING = TUNING.setting("cooling_share_per_channel_per_rod", 0.1 / 120);
    static final ReactorTuning.Setting HEAT_LOSS = TUNING.setting("heat_loss_share_per_tick", 0.001 / 120);
    static final ReactorTuning.Setting EXCHANGE_SPEED = TUNING.setting("exchange_share_per_tick", 1.0 / 60);
    /** Hull heat the relief valve blows off each tick after a SCRAM. */
    static final ReactorTuning.Setting SCRAM_VENT = TUNING.setting("scram_vent_share_per_tick", 0.005);
    static final ReactorTuning.Setting WARNING_AT = TUNING.setting("warning_heat_fraction", 0.7);
    static final ReactorTuning.Setting BLAST = TUNING.setting("meltdown_blast", 15);
    static final ReactorTuning.Setting RELEASE = TUNING.setting("meltdown_release_rad", 5_000);
    static final ReactorTuning.Setting FUEL_DOSE = TUNING.setting("fuel_rad_per_second", 2);
    static final ReactorTuning.Setting SPENT_DOSE = TUNING.setting("spent_fuel_rad_per_second", 30);

    /** 0 logarithmic, 1 square root. */
    static final ReactorTuning.Column FUNCTION = TUNING.column("function", 0);
    static final ReactorTuning.Column REACTIVITY = TUNING.column("reactivity", 600);
    static final ReactorTuning.Column FLUX_DIVISOR = TUNING.column("flux_divisor", 1);
    static final ReactorTuning.Column HEAT = TUNING.column("heat_per_flux", 5);
    static final ReactorTuning.Column YIELD = TUNING.column("yield", 1_000_000_000);

    public static MachineEntry<MultiblockMachineDefinition> PWR;

    static BlockEntry<Block> CASING, FUEL_CHANNEL, CONTROL_CHANNEL, COOLANT_CHANNEL, HEAT_EXCHANGER, HEAT_SINK,
            REFLECTOR, NEUTRON_SOURCE;

    private static final List<ItemEntry<ReactorFuelItem>> FUELS = new ArrayList<>();
    private static final List<ItemEntry<Item>> SPENT = new ArrayList<>();
    private static final String[] IDS = { "meu", "heu235", "mep", "mox", "thorium" };

    private PwrContent() {}

    public static void init() {
        fuel("meu", "Medium Enriched Uranium", 0, 900, 156, 5);
        fuel("heu235", "Highly Enriched Uranium-235", 1, 22.5, 1, 7.5);
        fuel("mep", "Reactor Grade Plutonium", 0, 1_000, 174, 7.5);
        fuel("mox", "MOX", 0, 900, 156, 7.5);
        fuel("thorium", "Thorium Mix", 0, 750, 139, 5);

        PwrCoolant.init();

        CASING = ReactorContent.casing("pwr_casing", "PWR Casing", "pwr_casing");
        FUEL_CHANNEL = column("pwr_fuel_channel", "PWR Fuel Channel", "pwr_fuel_side", "pwr_fuel_top");
        CONTROL_CHANNEL = column("pwr_control_channel", "PWR Control Channel", "pwr_control_side", "pwr_control_top");
        COOLANT_CHANNEL = column("pwr_coolant_channel", "PWR Coolant Channel", "pwr_channel_side", "pwr_channel_top");
        HEAT_EXCHANGER = ReactorContent.casing("pwr_heat_exchanger", "PWR Heat Exchanger", "pwr_heatex");
        HEAT_SINK = ReactorContent.casing("pwr_heat_sink", "PWR Heat Sink", "pwr_heatsink");
        REFLECTOR = ReactorContent.casing("pwr_reflector", "PWR Neutron Reflector", "pwr_reflector");
        NEUTRON_SOURCE = ReactorContent.casing("pwr_neutron_source", "PWR Neutron Source", "pwr_neutron_source");

        PWR = WF_MACHINES.multiblock("pwr", PwrMachine::new)
                .langValue("Pressurized Water Reactor")
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(() -> CASING.get())
                .tooltips(Component.translatable("wfcore.reactor.pwr.tooltip0"),
                        Component.translatable("wfcore.reactor.pwr.tooltip1"),
                        Component.translatable("wfcore.reactor.pwr.tooltip2"),
                        Component.translatable("wfcore.reactor.pwr.tooltip3"))
                .pattern(definition -> pattern(PwrShape.EXAMPLE))
                .workableCasingModel(WFCore.id("block/reactor/pwr_casing"), WFCore.id("block/reactor/pwr_controller"))
                .register();

        CoolantExchanger.init();
    }

    static IBlockPattern pattern(PwrShape shape) {
        var pattern = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP, RelativeDirection.RIGHT);
        for (String[] slice : shape.slices()) pattern.slice(slice);
        return pattern
                .where('S', controller(blocks(PWR.getBlock())))
                .where('C', blocks(CASING.get())
                        .or(abilities(PartAbility.IMPORT_ITEMS).setMinGlobalLimited(1).setMaxGlobalLimited(4, 1))
                        .or(abilities(PartAbility.EXPORT_ITEMS).setMinGlobalLimited(1).setMaxGlobalLimited(4, 1))
                        .or(abilities(PartAbility.IMPORT_FLUIDS).setMinGlobalLimited(1).setMaxGlobalLimited(4, 1))
                        .or(abilities(PartAbility.EXPORT_FLUIDS).setMinGlobalLimited(1).setMaxGlobalLimited(8, 2))
                        .or(abilities(PartAbility.MAINTENANCE).setExactLimit(1)))
                .where('T', blocks(CASING.get()))
                .where('B', blocks(CASING.get()))
                .where('G', blocks(GTBlocks.CASING_LAMINATED_GLASS.get(), CASING.get()))
                .where('I', blocks(FUEL_CHANNEL.get(), CONTROL_CHANNEL.get(), COOLANT_CHANNEL.get(),
                        HEAT_EXCHANGER.get(), HEAT_SINK.get(), REFLECTOR.get(), NEUTRON_SOURCE.get())
                        .or(air()))
                .build();
    }

    /** Whether {@code state} may stand in the core. */
    static boolean inside(BlockState state) {
        return state.isAir() || state.is(FUEL_CHANNEL.get()) || state.is(CONTROL_CHANNEL.get()) || state.is(COOLANT_CHANNEL.get()) ||
                state.is(HEAT_EXCHANGER.get()) || state.is(HEAT_SINK.get()) || state.is(REFLECTOR.get()) || state.is(NEUTRON_SOURCE.get());
    }

    private static void fuel(String id, String name, int function, double reactivity, double divisor, double heat) {
        FUELS.add(ReactorContent.solid("pwr_rod", "pwr_rod_" + id, "PWR Fuel Rod (" + name + ")", ReactorFuelItem::new));
        SPENT.add(ReactorContent.solid("pwr_rod", "pwr_spent_" + id, "Spent PWR Fuel Rod (" + name + ")", Item::new));
        TUNING.addFuel(WFCore.id("pwr_rod_" + id))
                .with(FUNCTION, function)
                .with(REACTIVITY, reactivity)
                .with(FLUX_DIVISOR, divisor)
                .with(HEAT, heat)
                .spent(WFCore.id("pwr_spent_" + id));
    }

    private static BlockEntry<Block> column(String id, String lang, String side, String end) {
        return WF_MACHINES.block(id, Block::new)
                .lang(lang)
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.strength(5, 6).sound(SoundType.METAL)
                        .isValidSpawn((state, getter, pos, entity) -> false))
                .blockstate((ctx, prov) -> prov.simpleBlock(ctx.getEntry(), prov.models()
                        .cubeColumn(ctx.getName(), texture(side), texture(end))))
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH)
                .item(BlockItem::new)
                .build()
                .register();
    }

    private static ResourceLocation texture(String name) {
        return WFCore.id("block/reactor/" + name);
    }

    public static void commonSetup() {
        FUELS.forEach(fuel -> ReactorContent.radioactive(fuel.get(), FUEL_DOSE.get()));
        SPENT.forEach(spent -> ReactorContent.radioactive(spent.get(), SPENT_DOSE.get()));
    }

    public static void addRecipes(RecipeOutput provider) {
        assemble(provider, "casing", new ItemStack(CASING.get(), 4))
                .inputItems(TagPrefix.plate, GTMaterials.Lead, 4)
                .inputItems(TagPrefix.plate, GTMaterials.StainlessSteel, 4)
                .save(provider);
        assemble(provider, "fuel_channel", new ItemStack(FUEL_CHANNEL.get(), 4))
                .inputItems(CASING.asStack())
                .inputItems(TagPrefix.pipeNormalFluid, GTMaterials.StainlessSteel, 4)
                .inputItems(TagPrefix.plate, GTMaterials.Lead, 4)
                .save(provider);
        assemble(provider, "control_channel", new ItemStack(CONTROL_CHANNEL.get(), 4))
                .inputItems(CASING.asStack())
                .inputItems(TagPrefix.dust, GTMaterials.Boron, 4)
                .inputItems(CustomTags.EV_CIRCUITS, 1)
                .save(provider);
        assemble(provider, "coolant_channel", new ItemStack(COOLANT_CHANNEL.get(), 4))
                .inputItems(CASING.asStack())
                .inputItems(TagPrefix.pipeNormalFluid, GTMaterials.Copper, 4)
                .inputItems(TagPrefix.plate, GTMaterials.Copper, 4)
                .save(provider);
        assemble(provider, "heat_exchanger", new ItemStack(HEAT_EXCHANGER.get(), 4))
                .inputItems(CASING.asStack())
                .inputItems(TagPrefix.plate, GTMaterials.Copper, 8)
                .inputItems(TagPrefix.pipeSmallFluid, GTMaterials.Titanium, 4)
                .save(provider);
        assemble(provider, "heat_sink", new ItemStack(HEAT_SINK.get(), 4))
                .inputItems(CASING.asStack())
                .inputItems(TagPrefix.plate, GTMaterials.Aluminium, 8)
                .inputItems(TagPrefix.plate, GTMaterials.Copper, 4)
                .save(provider);
        assemble(provider, "reflector", new ItemStack(REFLECTOR.get(), 4))
                .inputItems(CASING.asStack())
                .inputItems(TagPrefix.plate, GTMaterials.Beryllium, 8)
                .save(provider);
        assemble(provider, "neutron_source", new ItemStack(NEUTRON_SOURCE.get()))
                .inputItems(CASING.asStack())
                .inputItems(TagPrefix.dust, GTMaterials.Beryllium, 4)
                .inputItems(TagPrefix.dust, GTMaterials.Plutonium239, 1)
                .save(provider);
        assemble(provider, "controller", PWR.asStack())
                .inputItems(GTMultiMachines.LARGE_BOILER_STEEL.asStack())
                .inputItems(CASING.asStack(4))
                .inputItems(CustomTags.EV_CIRCUITS, 4)
                .save(provider);

        assemble(provider, "coolant_heat_exchanger", CoolantExchanger.EXCHANGER.asStack())
                .inputItems(CASING.asStack(4))
                .inputItems(HEAT_EXCHANGER.asStack(2))
                .inputItems(CustomTags.EV_CIRCUITS, 2)
                .save(provider);
        GTRecipeTypes.DISTILLERY_RECIPES.recipeBuilder(WFCore.id("reactor/pwr/heavy_water"))
                .circuitMeta(5)
                .inputFluids(GTMaterials.DistilledWater.getFluid(1_000))
                .outputFluids(new FluidStack(PwrCoolant.cold("heavy_water"), 100))
                .duration(200)
                .EUt(GTValues.VA[GTValues.HV])
                .save(provider);
        GTRecipeTypes.EXTRACTOR_RECIPES.recipeBuilder(WFCore.id("reactor/pwr/liquid_sodium"))
                .inputItems(TagPrefix.dust, GTMaterials.Sodium)
                .outputFluids(new FluidStack(PwrCoolant.cold("liquid_sodium"), 144))
                .duration(100)
                .EUt(GTValues.VA[GTValues.MV])
                .save(provider);

        rod(provider, 0, GTMaterials.Uranium238, 4, GTMaterials.Uranium235, 1);
        rod(provider, 1, GTMaterials.Uranium235, 4, GTMaterials.Uranium238, 1);
        rod(provider, 2, GTMaterials.Plutonium239, 3, GTMaterials.Uranium238, 2);
        rod(provider, 3, GTMaterials.Uranium238, 4, GTMaterials.Plutonium239, 1);
        rod(provider, 4, GTMaterials.Thorium, 4, GTMaterials.Uranium235, 1);
    }

    private static void rod(RecipeOutput provider, int fuel, MaterialRegistryEntry bulk,
                            int bulkCount, MaterialRegistryEntry seed, int seedCount) {
        assemble(provider, "rod_" + IDS[fuel], FUELS.get(fuel).asStack())
                .circuitMeta(fuel + 1)
                .inputItems(TagPrefix.plate, GTMaterials.StainlessSteel, 2)
                .inputItems(TagPrefix.dust, bulk, bulkCount)
                .inputItems(TagPrefix.dust, seed, seedCount)
                .save(provider);
    }

    private static com.gregtechceu.gtceu.data.recipe.builder.GTRecipeBuilder assemble(RecipeOutput provider, String id,
                                                                                      ItemStack out) {
        return GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/pwr/" + id))
                .outputItems(out)
                .duration(300)
                .EUt(GTValues.VA[GTValues.EV]);
    }
}
