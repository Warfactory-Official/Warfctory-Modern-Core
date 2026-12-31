package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.function.Supplier;

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.MachineInstanceFactory;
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
import com.gregtechceu.gtceu.common.data.GTRecipeModifiers;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.VehicleFactoryRecipes;
import com.norwood.wfcore.common.data.WFItems;
import com.norwood.wfcore.integration.combinedassault.drone.automation.AutomationFitting;
import net.neoforged.neoforge.common.NeoForge;

import com.tterrag.registrate.util.entry.BlockEntityEntry;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.abilities;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.any;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.blocks;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.controller;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.frames;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** Bases of wflib's autonomous drones, flown from CombinedAssault's drone items; touch only while CombinedAssault is loaded. */
public final class DroneBases {

    public static MachineEntry<MultiblockMachineDefinition> PORT;
    public static MachineEntry<MultiblockMachineDefinition> DEPOT;

    public static MachineEntry<MultiblockMachineDefinition> SITE;

    public static BlockEntry<DroneScreenBlock> SCREEN;
    public static BlockEntityEntry<DroneScreenBlockEntity> SCREEN_BE;

    private DroneBases() {}


    public static void init() {
        AutomationFitting.register();
        NeoForge.EVENT_BUS.addListener(DroneScreenBlock::onUse);
        PORT = base("drone_port", "Drone Port", DronePortMachine::new, DronePortMachine.SLICES);
        DEPOT = base("construction_depot", "Construction Depot", ConstructionDepotMachine::new, ConstructionDepotMachine.SLICES);
        SITE = site();
        SCREEN = WF_MACHINES.block("drone_screen", DroneScreenBlock::new)
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.strength(3, 6).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 4)
                        .isValidSpawn((state, level, pos, entity) -> false))
                .blockstate(NonNullBiConsumer.noop())
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH)
                .item(BlockItem::new)
                .model(NonNullBiConsumer.noop())
                .build()
                .register();
        SCREEN_BE = WF_MACHINES.blockEntity("drone_screen", DroneScreenBlockEntity::new).validBlock(SCREEN).register();
    }

    private static MachineEntry<MultiblockMachineDefinition> base(String name, String title,
                                                                  MachineInstanceFactory<? extends DroneBaseMachine> machine,
                                                                  String[][] slices) {
        // abilities() caches its hatch list, incomplete during registration
        Supplier<MultiPredicate> footing = () -> blocks(GTBlocks.CASING_STEEL_SOLID.get())
                .or(abilities(PartAbility.INPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1))
                .or(abilities(PartAbility.IMPORT_ITEMS).setMinGlobalLimited(1).setPreviewCount(1))
                .or(abilities(PartAbility.EXPORT_ITEMS).setMinGlobalLimited(1).setPreviewCount(1));
        return WF_MACHINES.multiblock(name, machine)
                .langValue(title)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .hasBER(false)
                .appearanceBlock(GTBlocks.CASING_STEEL_SOLID)
                .tooltips(Component.translatable("wfcore.machine." + name + ".tooltip"))
                .pattern(definition -> {
                    var pattern = MultiblockPatternBuilder.start(
                            RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.FRONT);
                    for (String[] slice : slices) {
                        pattern.slice(slice);
                    }
                    return pattern
                            .where('C', controller(blocks(definition.getBlock())))
                            .where('S', footing.get())
                            .where('T', blocks(GTBlocks.CASING_STEEL_SOLID.get()))
                            .where('F', frames(GTMaterials.Steel))
                            .where('G', blocks(GTBlocks.CASING_STEEL_GEARBOX.get()))
                            .where('P', blocks(GTBlocks.CASING_STEEL_PIPE.get()))
                            .where('D', blocks(GTBlocks.MACHINE_CASING_MV.get()))
                            .where('V', blocks(GTBlocks.CASING_GRATE.get()))
                            .where(' ', any())
                            .build();
                })
                .workableCasingModel(GTCEu.id("block/casings/solid/machine_casing_solid_steel"),
                        WFCore.id("block/multiblock/" + name))
                .register();
    }

    private static MachineEntry<MultiblockMachineDefinition> site() {
        return WF_MACHINES.multiblock("assembly_site", AssemblySiteMachine::new)
                .langValue("Drone Assembly Site")
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .recipeType(VehicleFactoryRecipes.ASSEMBLY_SITE)
                .recipeModifiers(GTRecipeModifiers.OC_NON_PERFECT, AssemblySiteMachine::pace)
                .regressWhenWaiting(false)
                .appearanceBlock(GTBlocks.CASING_STEEL_SOLID)
                .tooltips(Component.translatable("wfcore.machine.assembly_site.tooltip"))
                .pattern(definition -> MultiblockPatternBuilder.start(RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.FRONT)
                        .slice("SSS", "TTT", "TTT", "   ", "   ")
                        .slice("SSS", "TGD", "VVV", "   ", "   ")
                        .slice("SSS", "TGC", "VVV", " F ", " F ")
                        .slice("SSS", "TGD", "VVV", "   ", "   ")
                        .slice("SSS", "TTT", "TTT", "   ", "   ")
                        .where('C', controller(blocks(definition.getBlock())))
                        .where('S', blocks(GTBlocks.CASING_STEEL_SOLID.get())
                                .or(abilities(PartAbility.INPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1))
                                .or(abilities(PartAbility.IMPORT_ITEMS).setMinGlobalLimited(1).setPreviewCount(1))
                                .or(abilities(PartAbility.IMPORT_FLUIDS).setMaxGlobalLimited(2, 1))
                                .or(abilities(PartAbility.DATA_ACCESS).setMaxGlobalLimited(1, 0)))
                        .where('T', blocks(GTBlocks.CASING_STEEL_SOLID.get()))
                        .where('G', blocks(GTBlocks.CASING_STEEL_GEARBOX.get()))
                        .where('D', blocks(GTBlocks.MACHINE_CASING_MV.get()))
                        .where('V', blocks(GTBlocks.CASING_GRATE.get()))
                        .where('F', frames(GTMaterials.Steel))
                        .where(' ', any())
                        .build())
                .workableCasingModel(GTCEu.id("block/casings/solid/machine_casing_solid_steel"),
                        WFCore.id("block/multiblock/assembly_site"))
                .register();
    }

    public static void addRecipes(RecipeOutput provider) {
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("assembly_site"), SITE.asStack(), "CSC", "AHA", "PMP",
                'C', CustomTags.HV_CIRCUITS, 'S', GTItems.EMITTER_HV, 'A', GTItems.ROBOT_ARM_HV,
                'H', GTMachines.HULL[GTValues.HV].asStack(), 'M', GTItems.SENSOR_HV,
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.StainlessSteel));
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("drone_port"), PORT.asStack(), "CSC", "AHA", "PEP",
                'C', CustomTags.MV_CIRCUITS, 'S', GTItems.SENSOR_MV, 'A', GTItems.ROBOT_ARM_MV,
                'H', GTMachines.HULL[GTValues.MV].asStack(), 'E', GTItems.EMITTER_MV,
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Aluminium));
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("construction_depot"), DEPOT.asStack(), "CSC", "AHA", "PMP",
                'C', CustomTags.MV_CIRCUITS, 'S', GTItems.SENSOR_MV, 'A', GTItems.CONVEYOR_MODULE_MV,
                'H', GTMachines.HULL[GTValues.MV].asStack(), 'M', GTItems.ROBOT_ARM_MV,
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Steel));
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("drone_screen"), SCREEN.asStack(4), "GGG", "SCS", "PPP",
                'G', Items.GLASS_PANE, 'S', GTItems.COVER_SCREEN, 'C', CustomTags.MV_CIRCUITS,
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Aluminium));
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("automation_upgrade"), WFItems.AUTOMATION_UPGRADE.asStack(), "CWC", "AMA", "CPC",
                'C', CustomTags.MV_CIRCUITS, 'W', new MaterialEntry(TagPrefix.cableGtSingle, GTMaterials.Copper), 'A', GTItems.ROBOT_ARM_MV, 'M', GTItems.MACHINE_MEMORY_CARD,
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Aluminium));
    }
}
