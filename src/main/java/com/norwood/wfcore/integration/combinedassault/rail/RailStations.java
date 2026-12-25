package com.norwood.wfcore.integration.combinedassault.rail;

import java.util.function.Supplier;

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.MachineInstanceFactory;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.multiblock.pattern.MultiblockPatternBuilder;
import com.gregtechceu.gtceu.api.multiblock.MultiPredicate;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;
import com.norwood.wfcore.WFCore;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.abilities;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.air;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.any;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.blocks;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.controller;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.frames;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** GregTech stations over CombinedAssault's track; touch only while {@link #isLoaded}. */
public final class RailStations {

    public static MachineEntry<MultiblockMachineDefinition> LOADER;
    public static MachineEntry<MultiblockMachineDefinition> UNLOADER;
    public static MachineEntry<MultiblockMachineDefinition> FLUID;
    public static MachineEntry<MultiblockMachineDefinition> CRANE;

    private RailStations() {}

    public static boolean isLoaded() {
        return ModList.get().isLoaded("combinedassault");
    }

    public static void init() {
        LOADER = station("rail_loader", "Wagon Loader", RailLoaderMachine::new, RailLoaderMachine.SLICES,
                () -> abilities(PartAbility.IMPORT_ITEMS).setMinGlobalLimited(1));
        UNLOADER = station("rail_unloader", "Wagon Unloader", RailUnloaderMachine::new, RailUnloaderMachine.SLICES,
                () -> abilities(PartAbility.EXPORT_ITEMS).setMinGlobalLimited(1));
        FLUID = station("rail_fluid", "Tank Car Station", RailFluidMachine::new, RailFluidMachine.SLICES,
                () -> abilities(PartAbility.IMPORT_FLUIDS_1X, PartAbility.EXPORT_FLUIDS_1X).setMinGlobalLimited(1).setMaxGlobalLimited(1));
        CRANE = station("rail_crane", "Gantry Crane", RailCraneMachine::new, RailCraneMachine.slices(2), null);
    }

    /** @param cargo null: a crane, its bays repeat; built with the pattern: abilities() caches its hatch list, incomplete during registration */
    private static MachineEntry<MultiblockMachineDefinition> station(String name, String title,
                                                                     MachineInstanceFactory<? extends RailStationMachine> machine,
                                                                     String[][] slices, Supplier<MultiPredicate> cargo) {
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
                    for (int k = 0; k < slices.length; k++) {
                        pattern.sliceRepeatable(cargo == null && RailCraneMachine.repeated(k) ? 0 : 1, 1, slices[k]);
                    }
                    if (cargo == null) {
                        pattern.sliceStrategy(new RailCraneMachine.Bays());
                    }
                    MultiPredicate footing = blocks(GTBlocks.CASING_STEEL_SOLID.get())
                            .or(abilities(PartAbility.INPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1));
                    return pattern
                            .where('C', controller(blocks(definition.getBlock())))
                            .where('S', cargo == null ? footing : footing.or(cargo.get().setPreviewCount(1)))
                            .where('A', blocks(GTBlocks.CASING_ALUMINIUM_FROSTPROOF.get()))
                            .where('#', air())
                            .where('T', blocks(GTBlocks.CASING_STEEL_SOLID.get()))
                            .where('F', frames(GTMaterials.Steel))
                            .where('G', blocks(GTBlocks.CASING_STEEL_GEARBOX.get()))
                            .where('P', blocks(GTBlocks.CASING_STEEL_PIPE.get()))
                            .where('B', blocks(GTBlocks.CASING_BRONZE_BRICKS.get()))
                            .where(' ', any())
                            .build();
                })
                .workableCasingModel(GTCEu.id("block/casings/solid/machine_casing_solid_steel"),
                        GTCEu.id("block/multiblock/multiblock_workable"))
                .register();
    }

    public static void addRecipes(RecipeOutput provider) {
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("rail_loader"), LOADER.asStack(), "CMC", "GHG", "PMP",
                'C', CustomTags.LV_CIRCUITS, 'M', GTItems.CONVEYOR_MODULE_LV,
                'G', new MaterialEntry(TagPrefix.gear, GTMaterials.Bronze),
                'H', GTMachines.HULL[GTValues.LV].asStack(),
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Steel));
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("rail_unloader"), UNLOADER.asStack(), "CMC", "GHG", "PAP",
                'C', CustomTags.LV_CIRCUITS, 'M', GTItems.ELECTRIC_MOTOR_LV,
                'G', new MaterialEntry(TagPrefix.gear, GTMaterials.Steel),
                'H', GTMachines.HULL[GTValues.LV].asStack(),
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Steel),
                'A', GTItems.ROBOT_ARM_LV);
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("rail_fluid"), FLUID.asStack(), "CMC", "GHG", "PMP",
                'C', CustomTags.LV_CIRCUITS, 'M', GTItems.ELECTRIC_PUMP_LV,
                'G', new MaterialEntry(TagPrefix.pipeNormalFluid, GTMaterials.Bronze),
                'H', GTMachines.HULL[GTValues.LV].asStack(),
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Steel));
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("rail_crane"), CRANE.asStack(), "CMC", "GHG", "PMP",
                'C', CustomTags.MV_CIRCUITS, 'M', GTItems.ELECTRIC_MOTOR_MV,
                'G', new MaterialEntry(TagPrefix.gear, GTMaterials.Aluminium),
                'H', GTMachines.HULL[GTValues.MV].asStack(),
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Aluminium));
    }
}
