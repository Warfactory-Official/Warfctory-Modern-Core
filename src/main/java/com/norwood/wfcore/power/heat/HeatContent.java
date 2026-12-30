package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.multiblock.MultiPredicate;
import com.gregtechceu.gtceu.api.multiblock.pattern.MultiblockPatternBuilder;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

public final class HeatContent {

    public static final ReactorTuning TUNING = ReactorTuning.create("heat");
    static final ReactorTuning.Setting BUFFER = TUNING.setting("heater_buffer", 4_000);
    static final ReactorTuning.Setting BUFFER_LOSS = TUNING.setting("bed_heat_loss_share_per_tick", 0.004);
    static final ReactorTuning.Setting IDLE_LOSS = TUNING.setting("idle_loss_share_per_tick", 0.001);
    /** Blocks of a room one fire without a flue fills with smoke in a second, and seconds until a full room is clear again. */
    static final ReactorTuning.Setting SMOKE_BLOCKS = TUNING.setting("smoke_blocks_filled_per_second", 10);
    static final ReactorTuning.Setting SMOKE_CLEARS = TUNING.setting("smoke_seconds_to_clear", 20);
    static final ReactorTuning.Setting BRICK_RATE = TUNING.setting("fire_pit_heat_per_cover_step", 16);
    static final ReactorTuning.Setting FIREBOX_RATE = TUNING.setting("steel_bed_heat_per_damper_step", 160);
    static final ReactorTuning.Setting HEAT_PER_BURN_TICK = TUNING.setting("firebox_heat_per_furnace_tick", 8);
    static final ReactorTuning.Setting OIL_RATE = TUNING.setting("oil_bed_heat_per_step", 400);
    static final ReactorTuning.Setting ELECTRIC_EU = TUNING.setting("electric_bed_eu_per_step", 512);
    static final ReactorTuning.Setting ELECTRIC_EFFICIENCY = TUNING.setting("electric_bed_heat_per_eu", 0.9);
    static final ReactorTuning.Setting ALLOYER_HEAT = TUNING.setting("alloyer_heat_per_tick", 48);
    static final Map<HeatBed, ReactorTuning.Setting> ALLOYER_SPEED = Map.of(
            HeatBed.BRICK, TUNING.setting("alloyer_speed_fire_pit", 1),
            HeatBed.STEEL, TUNING.setting("alloyer_speed_steel_bed", 4),
            HeatBed.OIL, TUNING.setting("alloyer_speed_oil_bed", 4),
            HeatBed.ELECTRIC, TUNING.setting("alloyer_speed_electric_bed", 4));
    /** Ticks a hearth needs for about two thirds of the way to a new temperature. */
    static final ReactorTuning.Setting WARMING = TUNING.setting("hearth_warming_ticks", 200);
    static final ReactorTuning.Setting COLD_SPAN = TUNING.setting("celsius_below_range_that_stop_work", 300);
    static final ReactorTuning.Setting HOT_SPAN = TUNING.setting("celsius_above_range_for_most_slag", 200);
    static final ReactorTuning.Setting MOST_SLAG = TUNING.setting("most_metal_share_to_slag", 0.4);
    static final ReactorTuning.Setting OUTPUT_QUIRK = TUNING.setting("bed_output_quirk_share", 0.08);
    static final Map<HeatBed, Fire> FIRES = Map.of(
            HeatBed.BRICK, Fire.of("fire_pit", 520, 1420, 40, 85),
            HeatBed.STEEL, Fire.of("steel_bed", 750, 1650, 45, 30),
            HeatBed.OIL, Fire.of("oil_bed", 790, 1700, 35, 10));

    /**
     * Temperatures of a bed's lowest and highest step.
     *
     * @param quirk   most that one placed bed is off at a step
     * @param flicker most that the fire swings around it
     */
    record Fire(ReactorTuning.Setting low, ReactorTuning.Setting high, ReactorTuning.Setting quirk, ReactorTuning.Setting flicker) {

        private static Fire of(String bed, double low, double high, double quirk, double flicker) {
            return new Fire(TUNING.setting(bed + "_celsius_low", low), TUNING.setting(bed + "_celsius_high", high),
                    TUNING.setting(bed + "_celsius_quirk", quirk), TUNING.setting(bed + "_celsius_flicker", flicker));
        }
    }

    static final ReactorTuning.Setting BLAST_HEAT = TUNING.setting("blast_furnace_heat_per_tick", 16);
    static final Map<HeatBed, ReactorTuning.Setting> BLAST_SPEED = Map.of(
            HeatBed.BRICK, TUNING.setting("blast_furnace_speed_fire_pit", 1),
            HeatBed.STEEL, TUNING.setting("blast_furnace_speed_steel_bed", 1.5),
            HeatBed.OIL, TUNING.setting("blast_furnace_speed_oil_bed", 2),
            HeatBed.ELECTRIC, TUNING.setting("blast_furnace_speed_electric_bed", 3));
    static final ReactorTuning.Setting BURST_TICKS = TUNING.setting("boiler_burst_ticks", 600);
    static final ReactorTuning.Setting BURST_BLAST = TUNING.setting("boiler_burst_blast_power", 4);

    static final ReactorTuning.Column OIL_HEAT = TUNING.column("heat_per_mb", 80);

    static {
        liquid("creosote", 16);
        liquid("oil", 16);
        liquid("heavy_oil", 24);
        liquid("light_fuel", 80);
        liquid("heavy_fuel", 90);
        liquid("diesel", 200);
    }

    public static final Map<HeatBed, MachineEntry<MultiblockMachineDefinition>> BEDS = new HashMap<>();
    public static final Map<BoilerKind, MachineEntry<MultiblockMachineDefinition>> BOILERS = new HashMap<>();

    /** By metal. */
    public static final Map<String, ItemEntry<Item>> SLAG = new HashMap<>();
    static BlockEntry<PitCoverBlock> PIT_COVER;

    private HeatContent() {}

    private static void liquid(String fluid, double heat) {
        TUNING.addFuel(ResourceLocation.fromNamespaceAndPath("gtceu", fluid + "_bucket")).with(OIL_HEAT, heat);
    }

    public static void init() {
        SLAG.put("brass", ReactorContent.item("brass_slag", "Brass Slag", Item::new));
        SLAG.put("bronze", ReactorContent.item("bronze_slag", "Bronze Slag", Item::new));
        SLAG.put("red_alloy", ReactorContent.item("red_alloy_slag", "Red Alloy Slag", Item::new));
        SLAG.put("steel", ReactorContent.item("steel_slag", "Steel Slag", Item::new));

        PIT_COVER = WF_MACHINES.block("fire_pit_cover", PitCoverBlock::new)
                .lang("Fire Pit Cover")
                .initialProperties(() -> Blocks.BRICKS)
                .properties(p -> p.noOcclusion().isValidSpawn((state, getter, pos, entity) -> false))
                .blockstate(NonNullBiConsumer.noop())
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH)
                .item(BlockItem::new)
                .model(NonNullBiConsumer.noop())
                .build()
                .register();
        bed(HeatBed.BRICK, "Fire Pit", FirePitMachine::new, "heat_firebox", null, tip("pit.tooltip"));
        bed(HeatBed.STEEL, "Steel Heating Bed", info -> new FireboxMachine(info, HeatBed.STEEL), "heat_firebox",
                () -> abilities(PartAbility.IMPORT_ITEMS).setMaxGlobalLimited(3, 1), tip("bed.tooltip"));
        bed(HeatBed.OIL, "Oil-Fired Heating Bed", OilBurnerMachine::new, "heat_oil_burner",
                () -> abilities(PartAbility.IMPORT_FLUIDS).setMaxGlobalLimited(3, 1), tip("bed.tooltip"));
        bed(HeatBed.ELECTRIC, "Electric Heating Bed", ElectricHeaterMachine::new, "heat_electric_heater",
                () -> abilities(PartAbility.INPUT_ENERGY).setMaxGlobalLimited(4, 1), tip("bed.tooltip"));
        boiler(BoilerKind.SMALL, "Small Bronze Boiler");
        boiler(BoilerKind.BRONZE, "Bronze Boiler");
        boiler(BoilerKind.STEEL, "Steel Boiler");
        boiler(BoilerKind.TITANIUM, "Titanium Boiler");
        boiler(BoilerKind.TUNGSTENSTEEL, "Tungstensteel Boiler");
        boiler(BoilerKind.SUPERHEATER, "Superheater");
        StirlingContent.init();
    }

    static Component tip(String key, Object... args) {
        return Component.translatable("wfcore.power.heat." + key, args);
    }

    static ResourceLocation solid(String sheet) {
        return GTCEu.id("block/casings/solid/" + sheet.replace("_ctm", ""));
    }

    private static void bed(HeatBed kind, String lang, Function<BlockEntityCreationInfo, HeatMachine> factory, String overlay,
                            @Nullable Supplier<MultiPredicate> hatches, Component... tips) {
        Component[] all = Stream.concat(Stream.of(tip(kind.id + ".tooltip")), Stream.of(tips)).toArray(Component[]::new);
        BEDS.put(kind, machine(kind.id, lang, factory, kind.slices, kind.casing, solid(kind.sheet), overlay, pattern -> pattern
                .where('A', air())
                .where('C', hatches == null ? blocks(kind.casing.get()) : blocks(kind.casing.get()).or(hatches.get()))
                .where('B', blocks(kind.casing.get()))
                .where('F', blocks(kind.glowing.get()))
                .where('K', blocks(kind.core.get())), all));
    }

    private static void boiler(BoilerKind kind, String lang) {
        BOILERS.put(kind, machine(kind.id, lang, info -> new BoilerMachine(info, kind), kind.slices, kind.casing, solid(kind.sheet),
                kind == BoilerKind.SUPERHEATER ? "heat_superheater" : "heat_boiler", pattern -> pattern
                        .where('C', blocks(kind.casing.get())
                                .or(abilities(PartAbility.IMPORT_FLUIDS).setMaxGlobalLimited(3, 1))
                                .or(abilities(PartAbility.EXPORT_FLUIDS).setMaxGlobalLimited(3, 1)))
                        .where('D', blocks(kind.casing.get()))
                        .where('H', blocks(kind.casing.get()))
                        .where('P', blocks(kind.pipe.get()))
                        .where('A', air()),
                tip(kind == BoilerKind.SUPERHEATER ? "superheater.tooltip" : "boiler.tooltip." + kind.strongest.name().toLowerCase(Locale.ROOT)),
                tip("boiler.tooltip.rate", Math.round(kind.rate.get())), tip("boiler.tooltip.burst"), tip("boiler.tooltip.height")));
    }

    /** {@code cells} runs late: {@code PartAbility} memoizes its blocks on first read, for every multiblock. */
    static MachineEntry<MultiblockMachineDefinition> machine(String id, String lang, Function<BlockEntityCreationInfo, ? extends HeatMachine> factory,
                                                                      String[][] slices, Supplier<? extends Block> casing, ResourceLocation texture,
                                                                      String overlay, UnaryOperator<MultiblockPatternBuilder> cells, Component... tooltips) {
        return WF_MACHINES.multiblock(id, factory::apply)
                .langValue(lang)
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(casing)
                .tooltips(tooltips)
                .pattern(definition -> {
                    var pattern = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP,
                            RelativeDirection.RIGHT);
                    for (String[] slice : slices) {
                        pattern.slice(slice);
                    }
                    return cells.apply(pattern).where('S', controller(blocks(definition.getBlock()))).build();
                })
                .workableCasingModel(texture, WFCore.id("block/multiblock/" + overlay))
                .register();
    }

    static void shaped(RecipeOutput provider, String id, MachineEntry<MultiblockMachineDefinition> machine, Object... recipe) {
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("power/heat/" + id), machine.asStack(), recipe);
    }

    private static void crushed(RecipeOutput provider, String metal, MaterialRegistryEntry material) {
        GTRecipeTypes.MACERATOR_RECIPES.recipeBuilder(WFCore.id("crush_" + metal + "_slag"))
                .inputItems(SLAG.get(metal).asStack())
                .outputItems(TagPrefix.dustSmall, material, 2)
                .duration(100).EUt(2)
                .save(provider);
    }

    private static MaterialEntry plate(MaterialRegistryEntry material) {
        return new MaterialEntry(TagPrefix.plate, material);
    }

    public static void addRecipes(RecipeOutput provider) {
        crushed(provider, "brass", GTMaterials.Brass);
        crushed(provider, "bronze", GTMaterials.Bronze);
        crushed(provider, "red_alloy", GTMaterials.RedAlloy);
        crushed(provider, "steel", GTMaterials.Steel);
        var bronze = plate(GTMaterials.Bronze);
        StirlingContent.addRecipes(provider);
        shaped(provider, "bed_brick", BEDS.get(HeatBed.BRICK), "BBB", "BFB", "BBB",
                'B', GTBlocks.CASING_COKE_BRICKS.asStack(), 'F', Items.FURNACE);
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("power/heat/fire_pit_cover"), new ItemStack(PIT_COVER.get()), "BBB", "PPh", "BBB",
                'B', GTBlocks.CASING_COKE_BRICKS.asStack(), 'P', plate(GTMaterials.Iron));
        shaped(provider, "bed_steel", BEDS.get(HeatBed.STEEL), "PPP", "FBF", "PPP",
                'P', plate(GTMaterials.Steel), 'F', GTBlocks.FIREBOX_STEEL.asStack(), 'B', BEDS.get(HeatBed.BRICK).asStack());
        shaped(provider, "bed_oil", BEDS.get(HeatBed.OIL), "PUP", "CHC", "PFP",
                'P', plate(GTMaterials.Invar), 'U', GTItems.ELECTRIC_PUMP_LV.asStack(), 'C', CustomTags.LV_CIRCUITS,
                'H', GTMachines.HULL[GTValues.LV].asStack(), 'F', GTBlocks.FIREBOX_STEEL.asStack());
        shaped(provider, "bed_electric", BEDS.get(HeatBed.ELECTRIC), "WWW", "CHC", "PPP",
                'W', new MaterialEntry(TagPrefix.wireGtDouble, GTMaterials.Kanthal), 'C', CustomTags.HV_CIRCUITS,
                'H', GTMachines.HULL[GTValues.HV].asStack(), 'P', plate(GTMaterials.StainlessSteel));

        shaped(provider, "boiler_small", BOILERS.get(BoilerKind.SMALL), "PPP", "PhP", "PBP",
                'P', bronze, 'B', GTBlocks.CASING_BRONZE_BRICKS.asStack());
        upgrade(provider, BoilerKind.BRONZE, BoilerKind.SMALL, GTMaterials.Bronze, CustomTags.ULV_CIRCUITS);
        upgrade(provider, BoilerKind.STEEL, BoilerKind.BRONZE, GTMaterials.Steel, CustomTags.LV_CIRCUITS);
        upgrade(provider, BoilerKind.TITANIUM, BoilerKind.STEEL, GTMaterials.Titanium, CustomTags.EV_CIRCUITS);
        upgrade(provider, BoilerKind.TUNGSTENSTEEL, BoilerKind.TITANIUM, GTMaterials.TungstenSteel, CustomTags.IV_CIRCUITS);
        upgrade(provider, BoilerKind.SUPERHEATER, BoilerKind.STEEL, GTMaterials.Invar, CustomTags.LV_CIRCUITS);
    }

    private static void upgrade(RecipeOutput provider, BoilerKind to, BoilerKind from, MaterialRegistryEntry material, TagKey<Item> circuit) {
        shaped(provider, to.id, BOILERS.get(to), "PCP", "PBP", "PCP",
                'P', plate(material), 'C', circuit, 'B', BOILERS.get(from).asStack());
    }
}
