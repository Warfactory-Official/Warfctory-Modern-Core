package com.norwood.wfcore.reactor.pile;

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
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.entry.ItemEntry;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

public final class PileContent {

    public static final ReactorTuning TUNING = ReactorTuning.create("pile");

    static final ReactorTuning.Setting CONTROL_TRANSMISSION = TUNING.setting("control_rod_transmission_withdrawn", 0.5);
    static final ReactorTuning.Setting CONTROL_TICKS = TUNING.setting("control_rod_travel_ticks", 60);
    static final ReactorTuning.Setting SCRAM_DAMPING = TUNING.setting("scram_flux_factor", 0.05);
    /** Over nine loaded channels a rod breeds ~ channels^(1 - this) faster. */
    static final ReactorTuning.Setting SPREAD = TUNING.setting("neutron_loss_with_size", 0.75);
    static final ReactorTuning.Setting DEPLETION_RATE = TUNING.setting("depletion_per_neutron", 1);
    static final ReactorTuning.Setting HEAT_RATE = TUNING.setting("heat_factor", 0.1);
    static final ReactorTuning.Setting PASSIVE_COOLING = TUNING.setting("passive_cooling_per_tick", 0.0001);
    static final ReactorTuning.Setting VENT_COOLING = TUNING.setting("vent_cooling_per_tick", 0.003);
    static final ReactorTuning.Setting VENT_CAPACITY = TUNING.setting("vent_buffer_mb", 1000);
    static final ReactorTuning.Setting VENT_USE = TUNING.setting("vent_air_mb_per_tick", 5);
    static final ReactorTuning.Setting IGNITION = TUNING.setting("ignition_celsius", 800);
    static final ReactorTuning.Setting EXTINGUISH = TUNING.setting("extinguish_celsius", 500);
    static final ReactorTuning.Setting WARNING = TUNING.setting("warning_celsius", 600);
    static final ReactorTuning.Setting BURN_HEAT = TUNING.setting("fire_heat_per_tick", 0.15);
    static final ReactorTuning.Setting BURN_TICKS = TUNING.setting("fire_ticks_to_collapse", 1200);
    static final ReactorTuning.Setting FEED_AFTER = TUNING.setting("fire_ticks_until_air_feeds_it", 600);
    static final ReactorTuning.Setting AIR_FEED = TUNING.setting("fire_air_heat_per_tick", 0.002);
    static final ReactorTuning.Setting FIRE_RADIATION = TUNING.setting("fire_rad_per_second", 30);
    static final ReactorTuning.Setting BLAST_POWER = TUNING.setting("collapse_blast_power", 3);
    static final ReactorTuning.Setting BLAST_RADIATION = TUNING.setting("collapse_rad", 3000);
    static final ReactorTuning.Setting COLLAPSE_LOSS = TUNING.setting("collapse_block_loss", 0.35);

    static final ReactorTuning.Column SOURCE = TUNING.column("neutron_source", 0);
    static final ReactorTuning.Column REACTIVITY = TUNING.column("reactivity", 0);
    static final ReactorTuning.Column ROD_HEAT = TUNING.column("heat_per_neutron", 0);
    static final ReactorTuning.Column LIFE = TUNING.column("life", 0);
    static final ReactorTuning.Column RADIATION = TUNING.column("item_rad_per_second", 0);

    public static BlockEntry<Block> GRAPHITE, BRICK, FUEL_PORT, VENT_PORT, CONTROL_PORT, LOADER, VENT, CONTROL_DRIVE;
    public static ItemEntry<PileRodItem> NATURAL_URANIUM, PLUTONIUM, REACTOR_GRADE, WASTE, THORIUM, THORIUM_FUEL,
            INERT, NEUTRON_SOURCE;
    public static MachineEntry<MultiblockMachineDefinition> CHICAGO_PILE;

    private PileContent() {}

    public static void init() {
        fuels();
        GRAPHITE = ReactorContent.casing("pile_graphite", "Pile Graphite Block", "pile_graphite");
        BRICK = ReactorContent.casing("pile_brick", "Pile Shell Brick", "pile_brick");
        FUEL_PORT = ReactorContent.casing("pile_fuel_port", "Pile Fuel Channel Port", "pile_fuel_port");
        VENT_PORT = ReactorContent.casing("pile_vent_port", "Pile Ventilation Port", "pile_vent_port");
        CONTROL_PORT = ReactorContent.casing("pile_control_port", "Pile Control Channel Port", "pile_control_port");
        LOADER = ReactorContent.casing("pile_loader", "Pile Fuel Loader", "pile_loader");
        VENT = ReactorContent.casing("pile_vent", "Pile Vent", "pile_vent");
        CONTROL_DRIVE = ReactorContent.casing("pile_control_drive", "Pile Control Rod Drive", "pile_control_drive");

        NATURAL_URANIUM = ReactorContent.solid("pile_rod", "pile_rod_natural_uranium", "Natural Uranium Pile Rod", PileRodItem::new);
        PLUTONIUM = ReactorContent.solid("pile_rod", "pile_rod_plutonium239", "Plutonium-239 Pile Rod", PileRodItem::new);
        REACTOR_GRADE = ReactorContent.solid("pile_rod", "pile_rod_reactor_grade", "Reactor-Grade Plutonium Pile Rod", PileRodItem::new);
        WASTE = ReactorContent.solid("pile_rod", "pile_rod_waste", "Nuclear Waste Pile Rod", PileRodItem::new);
        THORIUM = ReactorContent.solid("pile_rod", "pile_rod_thorium", "Thorium Pile Rod", PileRodItem::new);
        THORIUM_FUEL = ReactorContent.solid("pile_rod", "pile_rod_thorium_fuel", "Bred Thorium Fuel Pile Rod", PileRodItem::new);
        INERT = ReactorContent.solid("pile_rod", "pile_rod_inert", "Inert Pile Push Rod", PileRodItem::new);
        NEUTRON_SOURCE = ReactorContent.solid("pile_rod", "pile_rod_source", "Neutron Source Pile Rod", PileRodItem::new);

        machine();
    }

    private static void fuels() {
        fuel("pile_rod_natural_uranium", 0, 1, 0.25, 25_000, 1).spent(WFCore.id("pile_rod_plutonium239"));
        fuel("pile_rod_plutonium239", 0, 1, 0.5, 3_000, 4).spent(WFCore.id("pile_rod_reactor_grade"));
        fuel("pile_rod_reactor_grade", 0, 1, 0.5, 4_000, 6).spent(WFCore.id("pile_rod_waste"));
        fuel("pile_rod_waste", 0, 1, 1.5, 0, 60);
        fuel("pile_rod_thorium", 0, 1, 0.25, 35_000, 0.5).spent(WFCore.id("pile_rod_thorium_fuel"));
        fuel("pile_rod_thorium_fuel", 0, 1, 0.5, 6_000, 4).spent(WFCore.id("pile_rod_waste"));
        fuel("pile_rod_inert", 0, 0, 0, 0, 0);
        fuel("pile_rod_source", 1, 0, 0, 0, 3);
    }

    private static ReactorTuning.Fuel fuel(String id, double source, double reactivity, double heat, double life,
                                           double radiation) {
        return TUNING.addFuel(WFCore.id(id)).with(SOURCE, source).with(REACTIVITY, reactivity).with(ROD_HEAT, heat)
                .with(LIFE, life).with(RADIATION, radiation);
    }

    private static void machine() {
        CHICAGO_PILE = WF_MACHINES.multiblock("chicago_pile", PileMachine::new)
                .langValue("Chicago Pile")
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(() -> BRICK.get())
                .tooltips(Component.translatable("wfcore.reactor.pile.tooltip0"),
                        Component.translatable("wfcore.reactor.pile.tooltip1"),
                        Component.translatable("wfcore.reactor.pile.tooltip2"),
                        Component.translatable("wfcore.reactor.pile.tooltip3"))
                .pattern(definition -> pattern(PileShape.STANDARD))
                .workableCasingModel(WFCore.id("block/reactor/pile_brick"), WFCore.id("block/multiblock/chicago_pile"))
                .register();
    }

    static IBlockPattern pattern(PileShape shape) {
        var pattern = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP, RelativeDirection.RIGHT);
        for (String[] slice : shape.slices()) pattern.slice(slice);
        return pattern
                .where('S', controller(blocks(CHICAGO_PILE.getBlock())))
                .where('B', blocks(BRICK.get())
                        .or(abilities(PartAbility.IMPORT_ITEMS).setMinGlobalLimited(1).setMaxGlobalLimited(4, 1))
                        .or(abilities(PartAbility.EXPORT_ITEMS).setMinGlobalLimited(1).setMaxGlobalLimited(4, 1))
                        .or(abilities(PartAbility.IMPORT_FLUIDS).setMinGlobalLimited(1).setMaxGlobalLimited(4, 1))
                        .or(abilities(PartAbility.MAINTENANCE).setMinGlobalLimited(1).setMaxGlobalLimited(1)))
                .where('X', blocks(BRICK.get()))
                .where('G', blocks(GRAPHITE.get()))
                .where('F', blocks(FUEL_PORT.get()))
                .where('V', blocks(VENT_PORT.get()))
                .where('C', blocks(CONTROL_PORT.get()))
                .where('L', blocks(LOADER.get()))
                .where('W', blocks(VENT.get()))
                .where('R', blocks(CONTROL_DRIVE.get()))
                .where(' ', any())
                .build();
    }

    public static void addRecipes(RecipeOutput provider) {
        MaterialEntry graphite = new MaterialEntry(TagPrefix.dust, GTMaterials.Graphite);
        MaterialEntry plate = new MaterialEntry(TagPrefix.plate, GTMaterials.Aluminium);
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/pile/controller"), CHICAGO_PILE.asStack(),
                "CPC", "GHG", "CPC", 'C', CustomTags.MV_CIRCUITS, 'P', plate, 'G', graphite,
                'H', GTMachines.HULL[GTValues.MV].asStack());
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/pile/graphite"), GRAPHITE.asStack(4),
                "GG", "GG", 'G', graphite);
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/pile/brick"), BRICK.asStack(4),
                "BG", "GB", 'B', Items.BRICK, 'G', graphite);
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/pile/fuel_port"), FUEL_PORT.asStack(),
                " P ", "PGP", " P ", 'P', plate, 'G', GRAPHITE.asStack());
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/pile/vent_port"), VENT_PORT.asStack(),
                "PGP", 'P', plate, 'G', GRAPHITE.asStack());
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/pile/control_port"), CONTROL_PORT.asStack(),
                "P", "G", "P", 'P', plate, 'G', GRAPHITE.asStack());
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/pile/loader"), LOADER.asStack(), "PPP",
                "CPP", "PPP", 'P', plate, 'C', GTItems.CONVEYOR_MODULE_MV);
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/pile/vent"), VENT.asStack(), "PPP", "PUP",
                "PPP", 'P', plate, 'U', GTItems.ELECTRIC_PUMP_MV);
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/pile/control_drive"),
                CONTROL_DRIVE.asStack(), "PPP", "PMP", "PPP", 'P', plate, 'M', GTItems.ELECTRIC_MOTOR_MV);

        rod(provider, "natural_uranium", NATURAL_URANIUM, GTMaterials.Uranium238);
        rod(provider, "thorium", THORIUM, GTMaterials.Thorium);
        rod(provider, "inert", INERT, GTMaterials.Aluminium);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/pile/source"))
                .inputItems(TagPrefix.dust, GTMaterials.Beryllium)
                .inputItems(TagPrefix.dust, GTMaterials.Uranium235)
                .inputItems(TagPrefix.plate, GTMaterials.Aluminium, 2)
                .outputItems(NEUTRON_SOURCE.asStack())
                .duration(400)
                .EUt(GTValues.VA[GTValues.MV])
                .save(provider);

        GTRecipeTypes.CENTRIFUGE_RECIPES.recipeBuilder(WFCore.id("reactor/pile/plutonium239"))
                .inputItems(PLUTONIUM.asStack())
                .outputItems(TagPrefix.dustSmall, GTMaterials.Uranium238, 3)
                .outputItems(TagPrefix.dustSmall, GTMaterials.Plutonium239)
                .duration(400)
                .EUt(GTValues.VA[GTValues.MV])
                .save(provider);
        GTRecipeTypes.CENTRIFUGE_RECIPES.recipeBuilder(WFCore.id("reactor/pile/reactor_grade"))
                .inputItems(REACTOR_GRADE.asStack())
                .outputItems(TagPrefix.dustSmall, GTMaterials.Uranium238, 3)
                .outputItems(TagPrefix.dustTiny, GTMaterials.Plutonium239)
                .outputItems(TagPrefix.dustTiny, GTMaterials.Plutonium241)
                .duration(400)
                .EUt(GTValues.VA[GTValues.MV])
                .save(provider);
        GTRecipeTypes.CENTRIFUGE_RECIPES.recipeBuilder(WFCore.id("reactor/pile/waste"))
                .inputItems(WASTE.asStack())
                .outputItems(TagPrefix.dustSmall, GTMaterials.Uranium238, 2)
                .outputItems(TagPrefix.dustTiny, GTMaterials.Plutonium241)
                .duration(800)
                .EUt(GTValues.VA[GTValues.MV])
                .save(provider);
        GTRecipeTypes.CENTRIFUGE_RECIPES.recipeBuilder(WFCore.id("reactor/pile/thorium_fuel"))
                .inputItems(THORIUM_FUEL.asStack())
                .outputItems(TagPrefix.dustSmall, GTMaterials.Thorium, 3)
                .outputItems(TagPrefix.dustTiny, GTMaterials.Uranium235, 2)
                .duration(400)
                .EUt(GTValues.VA[GTValues.MV])
                .save(provider);
    }

    private static void rod(RecipeOutput provider, String id, ItemEntry<PileRodItem> rod,
                            com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry material) {
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/pile/rod_" + id))
                .inputItems(TagPrefix.ingot, material)
                .inputItems(TagPrefix.plate, GTMaterials.Aluminium)
                .outputItems(rod.asStack())
                .duration(200)
                .EUt(GTValues.VA[GTValues.MV])
                .save(provider);
    }

    public static void commonSetup() {
        for (ReactorTuning.Fuel fuel : TUNING.fuels()) {
            double radiation = fuel.get(RADIATION);
            if (radiation > 0) {
                ReactorContent.radioactive(BuiltInRegistries.ITEM.get(fuel.item), radiation);
            }
        }
    }
}
