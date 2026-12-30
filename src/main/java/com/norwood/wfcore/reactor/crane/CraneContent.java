package com.norwood.wfcore.reactor.crane;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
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

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.norwood.wfcore.screen.ScreenPages;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

public final class CraneContent {

    public static final ReactorTuning TUNING = ReactorTuning.create("rod_crane");

    static final ReactorTuning.Setting EU = TUNING.setting("eu_per_tick", 120);
    static final ReactorTuning.Setting BRIDGE = TUNING.setting("bridge_blocks_per_tick", 0.12);
    static final ReactorTuning.Setting TROLLEY = TUNING.setting("trolley_blocks_per_tick", 0.1);
    static final ReactorTuning.Setting HOIST = TUNING.setting("hoist_blocks_per_tick", 0.2);
    static final ReactorTuning.Setting MAST = TUNING.setting("mast_blocks", 20);
    /** Time a spent rod stays in the container, 0 = none. */
    static final ReactorTuning.Setting COOLING = TUNING.setting("cooling_seconds", 120);

    public static BlockEntry<RunwayBlock> RUNWAY;
    static BlockEntry<ConsoleBlock> CONSOLE;
    public static MachineEntry<MultiblockMachineDefinition> CRANE;

    private CraneContent() {}

    public static void init() {
        ScreenPages.register(CranePage.ID, CranePage::buttons);
        RUNWAY = WF_MACHINES.block("crane_runway", RunwayBlock::new)
                .lang("Crane Runway")
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.strength(5, 6).sound(SoundType.METAL))
                .blockstate(NonNullBiConsumer.noop())
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH)
                .item(BlockItem::new)
                .model(NonNullBiConsumer.noop())
                .build()
                .register();
        CONSOLE = ReactorContent.casing("crane_console", "Crane Console Casing", "crane_console", ConsoleBlock::new);
        CRANE = WF_MACHINES.multiblock("rod_crane", CraneMachine::new)
                .langValue("Fuel Rod Crane")
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(GTBlocks.CASING_STEEL_SOLID)
                .tooltips(Component.translatable("wfcore.reactor.rod_crane.tooltip0"),
                        Component.translatable("wfcore.reactor.rod_crane.tooltip1"),
                        Component.translatable("wfcore.reactor.rod_crane.tooltip2"),
                        Component.translatable("wfcore.reactor.rod_crane.tooltip3"))
                .pattern(definition -> {
                    var pattern = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP,
                            RelativeDirection.RIGHT);
                    for (String[] slice : CraneMachine.SLICES) {
                        pattern.slice(slice);
                    }
                    return pattern
                            .where('S', controller(blocks(definition.getBlock())))
                            .where('K', blocks(CONSOLE.get()))
                            .where('X', blocks(GTBlocks.CASING_STEEL_SOLID.get()))
                            .where('C', blocks(GTBlocks.CASING_STEEL_SOLID.get())
                                    .or(abilities(PartAbility.IMPORT_ITEMS).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1))
                                    .or(abilities(PartAbility.EXPORT_ITEMS).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1))
                                    .or(abilities(PartAbility.INPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1))
                                    .or(abilities(PartAbility.MAINTENANCE).setMinGlobalLimited(1).setMaxGlobalLimited(1, 1)))
                            .where(' ', any())
                            .build();
                })
                .workableCasingModel(GTCEu.id("block/casings/solid/machine_casing_solid_steel"), WFCore.id("block/multiblock/rod_crane"))
                .register();
    }

    public static boolean isConsole(BlockState state) {
        return state.is(CONSOLE.get()) || state.is(CRANE.getBlock());
    }

    public static void addRecipes(RecipeOutput provider) {
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/rod_crane/controller"))
                .inputItems(GTMachines.HULL[GTValues.MV].asStack())
                .inputItems(CustomTags.MV_CIRCUITS, 4)
                .inputItems(GTItems.ELECTRIC_MOTOR_MV, 4)
                .inputItems(GTItems.ROBOT_ARM_MV, 1)
                .inputItems(TagPrefix.plate, GTMaterials.Steel, 16)
                .outputItems(CRANE.asStack())
                .duration(600).EUt(GTValues.VA[GTValues.MV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/rod_crane/console"))
                .inputItems(GTBlocks.CASING_STEEL_SOLID.asStack())
                .inputItems(CustomTags.LV_CIRCUITS, 1)
                .circuitMeta(9)
                .outputItems(CONSOLE.asStack(2))
                .duration(100).EUt(GTValues.VA[GTValues.MV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("reactor/rod_crane/runway"))
                .inputItems(TagPrefix.plate, GTMaterials.Steel, 4)
                .inputItems(TagPrefix.rodLong, GTMaterials.Steel, 2)
                .circuitMeta(10)
                .outputItems(RUNWAY.asStack(4))
                .duration(100).EUt(GTValues.VA[GTValues.LV]).save(provider);
    }
}
