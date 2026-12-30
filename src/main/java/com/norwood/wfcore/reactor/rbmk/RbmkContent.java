package com.norwood.wfcore.reactor.rbmk;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.multiblock.pattern.IBlockPattern;
import com.gregtechceu.gtceu.api.multiblock.pattern.MultiblockPatternBuilder;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorFuelItem;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.norwood.wfcore.reactor.SteamGrade;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import com.tterrag.registrate.providers.RegistrateBlockstateProvider;
import com.tterrag.registrate.util.entry.BlockEntry;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import com.tterrag.registrate.util.entry.ItemEntry;
import org.jetbrains.annotations.Nullable;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

public final class RbmkContent {

    public static final ReactorTuning TUNING = ReactorTuning.create("rbmk");

    /** Pace of everything thermal; power and steady heat do not depend on it. */
    static final ReactorTuning.Setting HEAT_PACE = TUNING.setting("heat_pace", 0.2);
    static final ReactorTuning.Setting HEAT_FLOW = TUNING.setting("column_heat_flow", 0.2);
    static final ReactorTuning.Setting COOL_INNER = TUNING.setting("passive_cooling_inner", 0.1);
    static final ReactorTuning.Setting COOL_OUTER = TUNING.setting("passive_cooling_edge", 2.5);
    static final ReactorTuning.Setting ROD_TICKS = TUNING.setting("control_rod_travel_ticks", 361);
    static final ReactorTuning.Setting TIP_SURGE = TUNING.setting("graphite_tip_surge", 3);
    static final ReactorTuning.Setting VOID_GAIN = TUNING.setting("void_extra_neutrons", 0.1);
    static final ReactorTuning.Setting VOID_TICKS = TUNING.setting("void_ticks", 100);
    static final ReactorTuning.Setting HEAT_PROVISION = TUNING.setting("hull_to_column_share", 0.2);
    static final ReactorTuning.Setting ABSORBER_HEAT = TUNING.setting("absorber_degrees_per_flux", 0.05);
    static final ReactorTuning.Setting FLUX_RANGE = TUNING.setting("flux_range", 5);
    static final ReactorTuning.Setting COOLER_RATE = TUNING.setting("cooler_degrees_per_tick", 2);
    static final ReactorTuning.Setting AUTO_LOW = TUNING.setting("auto_rod_open_below_celsius", 200);
    static final ReactorTuning.Setting AUTO_HIGH = TUNING.setting("auto_rod_closed_above_celsius", 800);
    static final ReactorTuning.Setting MAX_HEAT = TUNING.setting("column_meltdown_celsius", 1500);
    static final ReactorTuning.Setting WARNING = TUNING.setting("warning_celsius", 1000);
    static final ReactorTuning.Setting EU_PER_DEGREE = TUNING.setting("eu_per_degree", 32);
    private static final ReactorTuning.Setting[] BOIL_POINT = {
            TUNING.setting("boil_celsius_low", 100), TUNING.setting("boil_celsius_high_pressure", 300),
            TUNING.setting("boil_celsius_superheated", 450), TUNING.setting("boil_celsius_supercritical", 600) };
    static final ReactorTuning.Setting IRRADIATION_FLUX = TUNING.setting("irradiation_flux", 10_000);
    static final ReactorTuning.Setting SPENT_AT = TUNING.setting("spent_at_burnup", 0.98);
    static final ReactorTuning.Setting OPEN_DOSE = TUNING.setting("open_lid_rad_per_flux", 0.2);
    static final ReactorTuning.Setting BLAST_POWER = TUNING.setting("meltdown_blast_power", 16);
    static final ReactorTuning.Setting BLAST_RADIATION = TUNING.setting("meltdown_rad", 60_000);

    static final ReactorTuning.Column REACTIVITY = TUNING.column("reactivity", 0);
    static final ReactorTuning.Column SELF_RATE = TUNING.column("self_rate", 0);
    static final ReactorTuning.Column CURVE = TUNING.column("burn_curve", RbmkSim.CURVE_LOG);
    static final ReactorTuning.Column DEPLETION = TUNING.column("depletion_curve", RbmkSim.DEPLETION_RAISING);
    static final ReactorTuning.Column NEUTRONS = TUNING.column("neutrons_used", RbmkSim.NEUTRONS_SLOW);
    static final ReactorTuning.Column EMITS_FAST = TUNING.column("emits_fast", 1);
    static final ReactorTuning.Column ROD_HEAT = TUNING.column("heat_per_flux", 1);
    static final ReactorTuning.Column DIFFUSION = TUNING.column("core_to_hull", 0.06);
    static final ReactorTuning.Column MELTING = TUNING.column("melting_celsius", 2865);
    static final ReactorTuning.Column LIFE = TUNING.column("life_flux", 6_250_000);
    static final ReactorTuning.Column XENON_GEN = TUNING.column("xenon_gain_per_flux", 0.005);
    static final ReactorTuning.Column XENON_BURN = TUNING.column("xenon_burn_per_flux_squared", 2.0e-4);
    static final ReactorTuning.Column RADIATION = TUNING.column("item_rad_per_second", 0);

    public static BlockEntry<Block> CASING, FUEL_CHANNEL, STEAM_CHANNEL, CONTROL_ROD, AUTO_ROD, MODERATOR, REFLECTOR,
            ABSORBER, COOLER, IRRADIATION_CHANNEL, BLANK;
    public static ItemEntry<ReactorFuelItem> NATURAL_URANIUM, LEU, PLUTONIUM, MOX, THORIUM, SOURCE, SPENT;
    public static MachineEntry<MultiblockMachineDefinition> RBMK;

    private RbmkContent() {}

    public static void init() {
        fuels();
        Irradiation.init();
        CASING = ReactorContent.casing("rbmk_casing", "RBMK Casing", "rbmk_casing");
        FUEL_CHANNEL = column("rbmk_fuel_channel", "RBMK Fuel Channel", Block.Properties::noOcclusion,
                prov -> prov.models().getExistingFile(WFCore.id("block/rbmk_fuel_channel")));
        STEAM_CHANNEL = column("rbmk_steam_channel", "RBMK Steam Channel", "steam");
        CONTROL_ROD = column("rbmk_control_rod", "RBMK Control Rod", "control");
        AUTO_ROD = column("rbmk_auto_rod", "RBMK Automatic Control Rod", "auto");
        MODERATOR = column("rbmk_moderator", "RBMK Graphite Moderator", "moderator");
        REFLECTOR = column("rbmk_reflector", "RBMK Neutron Reflector", "reflector");
        ABSORBER = column("rbmk_absorber", "RBMK Boron Absorber", "absorber");
        COOLER = column("rbmk_cooler", "RBMK Cooler", "cooler");
        IRRADIATION_CHANNEL = column("rbmk_irradiation_channel", "RBMK Irradiation Channel", "irradiation");
        BLANK = column("rbmk_blank", "RBMK Structural Column", "blank");

        NATURAL_URANIUM = item("rbmk_fuel_natural_uranium", "RBMK Natural Uranium Rod");
        LEU = item("rbmk_fuel_leu", "RBMK Low Enriched Uranium Rod");
        PLUTONIUM = item("rbmk_fuel_plutonium", "RBMK Plutonium Rod");
        MOX = item("rbmk_fuel_mox", "RBMK MOX Rod");
        THORIUM = item("rbmk_fuel_thorium", "RBMK Thorium Rod");
        SOURCE = item("rbmk_fuel_source", "RBMK Radium-Beryllium Source Rod");
        SPENT = item("rbmk_spent_fuel", "Spent RBMK Rod");

        machine();
    }

    private static ItemEntry<ReactorFuelItem> item(String id, String lang) {
        return ReactorContent.rod("rbmk_rod", id, lang, ReactorFuelItem::new);
    }

    private static void fuels() {
        fuel("rbmk_fuel_natural_uranium", 15, RbmkSim.CURVE_LOG, 1).with(ROD_HEAT, 0.65);
        fuel("rbmk_fuel_leu", 20, RbmkSim.CURVE_LOG, 2).with(ROD_HEAT, 0.65);
        fuel("rbmk_fuel_plutonium", 35, RbmkSim.CURVE_SQRT, 8).with(MELTING, 2744).with(ROD_HEAT, 0.6)
                .with(DEPLETION, RbmkSim.DEPLETION_GENTLE);
        fuel("rbmk_fuel_mox", 40, RbmkSim.CURVE_LOG, 6).with(MELTING, 2815).with(ROD_HEAT, 0.6);
        fuel("rbmk_fuel_thorium", 20, RbmkSim.CURVE_PLATEAU, 1).with(MELTING, 3350).with(ROD_HEAT, 0.65)
                .with(DEPLETION, RbmkSim.DEPLETION_BOOSTED);
        fuel("rbmk_fuel_source", 0, RbmkSim.CURVE_PASSIVE, 3).with(SELF_RATE, 20).with(ROD_HEAT, 0.035)
                .with(DIFFUSION, 0.5).with(MELTING, 700).with(EMITS_FAST, 0).with(XENON_GEN, 0)
                .with(DEPLETION, RbmkSim.DEPLETION_LINEAR);
    }

    private static ReactorTuning.Fuel fuel(String id, double reactivity, int curve, double radiation) {
        return TUNING.addFuel(WFCore.id(id)).with(REACTIVITY, reactivity).with(CURVE, curve)
                .with(RADIATION, radiation).spent(WFCore.id("rbmk_spent_fuel"));
    }

    private static BlockEntry<Block> column(String id, String lang, String texture) {
        return column(id, lang, UnaryOperator.identity(),
                prov -> prov.models().cubeColumn(id, texture(texture + "_side"), texture(texture + "_top")));
    }

    private static BlockEntry<Block> column(String id, String lang, UnaryOperator<Block.Properties> properties,
                                            Function<RegistrateBlockstateProvider, ModelFile> model) {
        return WF_MACHINES.block(id, Block::new)
                .lang(lang)
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> properties.apply(p).strength(5, 6).sound(SoundType.METAL)
                        .isValidSpawn((state, getter, pos, entity) -> false))
                .blockstate((ctx, prov) -> prov.simpleBlock(ctx.getEntry(), model.apply(prov)))
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH)
                .item(BlockItem::new)
                .build()
                .register();
    }

    private static ResourceLocation texture(String name) {
        return WFCore.id("block/reactor/rbmk_" + name);
    }

    static void describe(ReactorTuning.Fuel row, RbmkSim.Fuel spec) {
        spec.reactivity = row.get(REACTIVITY);
        spec.selfRate = row.get(SELF_RATE);
        spec.curve = (int) row.get(CURVE);
        spec.depletion = (int) row.get(DEPLETION);
        spec.neutrons = (int) row.get(NEUTRONS);
        spec.emitsFast = row.get(EMITS_FAST) > 0;
        spec.heat = row.get(ROD_HEAT) * HEAT_PACE.get();
        spec.diffusion = row.get(DIFFUSION) * HEAT_PACE.get();
        spec.meltingPoint = row.get(MELTING);
        spec.life = row.get(LIFE);
        spec.xenonGen = row.get(XENON_GEN);
        spec.xenonBurn = row.get(XENON_BURN);
    }

    static void describe(RbmkSim.Params params) {
        double pace = HEAT_PACE.get();
        params.heatFlow = HEAT_FLOW.get() * pace;
        params.coolInner = COOL_INNER.get() * pace;
        params.coolOuter = COOL_OUTER.get() * pace;
        params.rodSpeed = 1 / Math.max(1, ROD_TICKS.get());
        params.tipSurge = TIP_SURGE.get();
        params.voidGain = VOID_GAIN.get();
        params.fluxRange = FLUX_RANGE.asInt();
        params.coolerRate = COOLER_RATE.get() * pace;
        params.heatProvision = HEAT_PROVISION.get() * pace;
        params.absorberHeat = ABSORBER_HEAT.get() * pace;
        params.autoLow = AUTO_LOW.get();
        params.autoHigh = AUTO_HIGH.get();
    }

    static double boilPoint(int grade) {
        return BOIL_POINT[grade].get();
    }

    static byte columnType(Block block) {
        if (FUEL_CHANNEL.is(block)) return RbmkSim.FUEL;
        if (STEAM_CHANNEL.is(block)) return RbmkSim.STEAM;
        if (CONTROL_ROD.is(block)) return RbmkSim.CONTROL;
        if (AUTO_ROD.is(block)) return RbmkSim.AUTO;
        if (MODERATOR.is(block)) return RbmkSim.MODERATOR;
        if (REFLECTOR.is(block)) return RbmkSim.REFLECTOR;
        if (ABSORBER.is(block)) return RbmkSim.ABSORBER;
        if (COOLER.is(block)) return RbmkSim.COOLER;
        if (IRRADIATION_CHANNEL.is(block)) return RbmkSim.IRRADIATION;
        if (BLANK.is(block)) return RbmkSim.BLANK;
        return RbmkSim.NONE;
    }

    static IBlockPattern pattern(RbmkShape shape) {
        var pattern = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP, RelativeDirection.RIGHT);
        for (String[] slice : shape.slices()) pattern.slice(slice);
        Block[] columns = { BLANK.get(), FUEL_CHANNEL.get(), STEAM_CHANNEL.get(), CONTROL_ROD.get(), AUTO_ROD.get(), MODERATOR.get(),
                REFLECTOR.get(), ABSORBER.get(), COOLER.get(), IRRADIATION_CHANNEL.get() };
        for (Block column : columns) pattern.where((char) ('0' + columnType(column)), blocks(column));
        return pattern
                .where('S', controller(blocks(RBMK.getBlock())))
                .where(RbmkShape.WALL, blocks(CASING.get()))
                .where(RbmkShape.BASE, blocks(CASING.get())
                        .or(abilities(PartAbility.IMPORT_FLUIDS).setMinGlobalLimited(1).setMaxGlobalLimited(6, 2))
                        .or(abilities(PartAbility.EXPORT_FLUIDS).setMinGlobalLimited(1).setMaxGlobalLimited(6, 2))
                        .or(abilities(PartAbility.IMPORT_ITEMS).setMaxGlobalLimited(4, 0))
                        .or(abilities(PartAbility.EXPORT_ITEMS).setMaxGlobalLimited(4, 0))
                        .or(abilities(PartAbility.MAINTENANCE).setMinGlobalLimited(1).setMaxGlobalLimited(1)))
                .build();
    }

    private static void machine() {
        RBMK = WF_MACHINES.multiblock("rbmk", RbmkMachine::new)
                .langValue("RBMK Reactor")
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(() -> CASING.get())
                .tooltips(Component.translatable("wfcore.reactor.rbmk.tooltip0"),
                        Component.translatable("wfcore.reactor.rbmk.tooltip1"),
                        Component.translatable("wfcore.reactor.rbmk.tooltip2"),
                        Component.translatable("wfcore.reactor.rbmk.tooltip3"),
                        Component.translatable("wfcore.reactor.rbmk.tooltip4"))
                .recipeType(Irradiation.RECIPES)
                .pattern(definition -> pattern(RbmkShape.EXAMPLE))
                .workableCasingModel(WFCore.id("block/reactor/rbmk_casing"), WFCore.id("block/multiblock/rbmk"))
                .register();
    }

    public static void addRecipes(RecipeOutput provider) {
        MaterialEntry steel = new MaterialEntry(TagPrefix.plate, GTMaterials.StainlessSteel);
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/rbmk/controller"), RBMK.asStack(),
                "CPC", "SHS", "CPC", 'C', CustomTags.EV_CIRCUITS, 'P', steel, 'S', GTItems.SENSOR_EV,
                'H', GTMachines.HULL[GTValues.EV].asStack());
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/rbmk/casing"), CASING.asStack(4),
                "PP", "PP", 'P', steel);
        column(provider, "blank", BLANK, TagPrefix.plate, GTMaterials.StainlessSteel);
        column(provider, "fuel_channel", FUEL_CHANNEL, TagPrefix.pipeNormalFluid, GTMaterials.StainlessSteel);
        column(provider, "steam_channel", STEAM_CHANNEL, TagPrefix.pipeLargeFluid, GTMaterials.StainlessSteel);
        column(provider, "control_rod", CONTROL_ROD, TagPrefix.rodLong, GTMaterials.StainlessSteel);
        column(provider, "moderator", MODERATOR, TagPrefix.dust, GTMaterials.Graphite);
        column(provider, "reflector", REFLECTOR, TagPrefix.dust, GTMaterials.Beryllium);
        column(provider, "absorber", ABSORBER, TagPrefix.dust, GTMaterials.Boron);
        column(provider, "cooler", COOLER, TagPrefix.pipeSmallFluid, GTMaterials.Aluminium);
        column(provider, "irradiation_channel", IRRADIATION_CHANNEL, TagPrefix.pipeHugeFluid, GTMaterials.StainlessSteel);
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/rbmk/auto_rod"), AUTO_ROD.asStack(),
                "C", "R", "M", 'C', CustomTags.EV_CIRCUITS, 'R', CONTROL_ROD.asStack(), 'M', GTItems.ELECTRIC_MOTOR_EV);

        rod(provider, "natural_uranium", NATURAL_URANIUM, GTMaterials.Uranium238, null);
        rod(provider, "leu", LEU, GTMaterials.Uranium238, GTMaterials.Uranium235);
        rod(provider, "plutonium", PLUTONIUM, GTMaterials.Uranium238, GTMaterials.Plutonium239);
        rod(provider, "mox", MOX, GTMaterials.Plutonium239, GTMaterials.Uranium235);
        rod(provider, "thorium", THORIUM, GTMaterials.Thorium, null);
        rod(provider, "source", SOURCE, GTMaterials.Beryllium, GTMaterials.Radium);
    }

    private static void column(RecipeOutput provider, String id, BlockEntry<Block> block, Holder<TagPrefix> prefix,
                               MaterialRegistryEntry material) {
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/rbmk/" + id))
                .inputItems(CASING.asStack())
                .inputItems(prefix, material, 2)
                .outputItems(block.asStack())
                .duration(200)
                .EUt(GTValues.VA[GTValues.EV])
                .save(provider);
    }

    private static void rod(RecipeOutput provider, String id, ItemEntry<ReactorFuelItem> rod,
                            MaterialRegistryEntry bulk, @Nullable MaterialRegistryEntry fissile) {
        var recipe = GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/rbmk/rod_" + id))
                .circuitMeta(10)
                .inputItems(TagPrefix.dust, bulk, fissile == null ? 7 : 6)
                .inputItems(TagPrefix.plate, GTMaterials.StainlessSteel, 2)
                .outputItems(rod.asStack())
                .duration(400)
                .EUt(GTValues.VA[GTValues.EV]);
        if (fissile != null) recipe.inputItems(TagPrefix.dust, fissile);
        recipe.save(provider);
    }

    public static void commonSetup() {
        for (ReactorTuning.Fuel fuel : TUNING.fuels()) {
            ReactorContent.radioactive(BuiltInRegistries.ITEM.get(fuel.item), fuel.get(RADIATION));
        }
        ReactorContent.radioactive(SPENT.asItem(), 40);
    }
}
