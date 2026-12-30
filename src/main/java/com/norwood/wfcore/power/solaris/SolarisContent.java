package com.norwood.wfcore.power.solaris;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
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
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;

import com.tterrag.registrate.util.entry.BlockEntityEntry;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.reactor.ReactorTuning;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** Solaris Furnace: a blast furnace tower lit by mirrors around it. */
public final class SolarisContent {

    public static final ReactorTuning TUNING = ReactorTuning.create("solaris");

    static final ReactorTuning.Setting MIRRORS_PER_RUN = TUNING.setting("mirrors_per_extra_recipe", 4);
    static final ReactorTuning.Setting MOST_RUNS = TUNING.setting("most_recipes_at_once", 9);
    static final ReactorTuning.Setting KELVIN_PER_MIRROR = TUNING.setting("coil_kelvin_per_mirror_and_layer", 1_800);
    static final ReactorTuning.Setting MOST_LOSS = TUNING.setting("most_metal_share_burnt", 0.4);

    public static MachineEntry<MultiblockMachineDefinition> FURNACE;
    public static BlockEntry<MirrorBlock> MIRROR;
    public static BlockEntityEntry<MirrorBlockEntity> MIRROR_BE;
    public static ItemEntry<AimingToolItem> TOOL;

    private SolarisContent() {}

    public static void init() {
        MIRROR = WF_MACHINES.block("solaris_mirror", MirrorBlock::new)
                .lang("Solaris Mirror")
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.strength(2, 6).sound(SoundType.METAL).noOcclusion().isValidSpawn((state, getter, pos, entity) -> false))
                .blockstate(NonNullBiConsumer.noop())
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH)
                .item(BlockItem::new)
                .model(NonNullBiConsumer.noop())
                .build()
                .register();
        MIRROR_BE = WF_MACHINES.blockEntity("solaris_mirror", MirrorBlockEntity::new).validBlock(MIRROR).register();
        TOOL = WF_MACHINES.item("solaris_aiming_tool", AimingToolItem::new)
                .lang("Mirror Aiming Tool")
                .properties(p -> p.stacksTo(1))
                .model(NonNullBiConsumer.noop())
                .register();
        FURNACE = WF_MACHINES.multiblock("solaris_furnace", SolarisMachine::new)
                .langValue("Solaris Furnace")
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .recipeType(GTRecipeTypes.BLAST_RECIPES)
                .recipeModifier(SolarisMachine::modifyRecipe)
                .tooltips(Component.translatable("wfcore.power.solaris.tooltip0"),
                        Component.translatable("wfcore.power.solaris.tooltip1"),
                        Component.translatable("wfcore.power.solaris.tooltip2"),
                        Component.translatable("wfcore.power.solaris.tooltip3"))
                .appearanceBlock(GTBlocks.CASING_INVAR_HEATPROOF)
                .pattern(definition -> {
                    var pattern = MultiblockPatternBuilder.start(RelativeDirection.UP, RelativeDirection.BACK, RelativeDirection.RIGHT);
                    for (String[] layer : SolarisShape.BASE) pattern.slice(layer);
                    pattern.sliceRepeatable(SolarisShape.LEAST, SolarisShape.MOST, SolarisShape.COILS);
                    for (String[] layer : SolarisShape.TOP) pattern.slice(layer);
                    return pattern
                            .where('S', controller(blocks(definition.getBlock())))
                            .where('X', blocks(GTBlocks.CASING_INVAR_HEATPROOF.get())
                                    .or(autoAbilities(definition.getRecipeTypes()))
                                    .or(autoAbilities(true, false, false))
                                    .or(abilities(PartAbility.MUFFLER).setMaxGlobalLimited(1)))
                            .where('H', blocks(GTBlocks.CASING_INVAR_HEATPROOF.get()))
                            .where('P', blocks(WFBlocks.SOLAR_PANEL_CASING.get()))
                            .where('C', heatingCoils())
                            .where('G', blocks(GTBlocks.CASING_TEMPERED_GLASS.get()))
                            .where('#', air())
                            .where(' ', any())
                            .build();
                })
                .workableCasingModel(GTCEu.id("block/casings/solid/machine_casing_heatproof"), WFCore.id("block/multiblock/solaris_furnace"))
                .register();
    }

    public static void addRecipes(RecipeOutput provider) {
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("solaris/aiming_tool"), TOOL.asStack(),
                " LS", " RP", "R  ",
                'L', new MaterialEntry(TagPrefix.lens, GTMaterials.Glass), 'S', new MaterialEntry(TagPrefix.screw, GTMaterials.Steel),
                'R', new MaterialEntry(TagPrefix.rod, GTMaterials.Steel), 'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Aluminium));
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("solaris/mirror"))
                .inputItems(TagPrefix.plate, GTMaterials.Glass, 2)
                .inputItems(TagPrefix.foil, GTMaterials.Silver, 4)
                .inputItems(TagPrefix.frameGt, GTMaterials.Steel)
                .inputItems(GTItems.ELECTRIC_MOTOR_LV)
                .outputItems(MIRROR.asStack())
                .duration(200).EUt(GTValues.VA[GTValues.MV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("solaris/panel_casing"))
                .inputItems(GTBlocks.CASING_INVAR_HEATPROOF.asStack())
                .inputItems(TagPrefix.plate, GTMaterials.Silicon, 2)
                .inputItems(TagPrefix.plate, GTMaterials.Glass, 2)
                .outputItems(WFBlocks.SOLAR_PANEL_CASING.asStack())
                .duration(100).EUt(GTValues.VA[GTValues.MV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("solaris/furnace"))
                .inputItems(GTMachines.HULL[GTValues.HV].asStack())
                .inputItems(com.gregtechceu.gtceu.common.data.machines.GTMultiMachines.ELECTRIC_BLAST_FURNACE.asStack())
                .inputItems(CustomTags.HV_CIRCUITS, 4)
                .inputItems(GTItems.SENSOR_HV, 2)
                .inputItems(TagPrefix.plate, GTMaterials.Copper, 8)
                .outputItems(FURNACE.asStack())
                .duration(600).EUt(GTValues.VA[GTValues.HV]).save(provider);
    }
}
