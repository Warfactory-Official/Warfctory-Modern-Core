package com.norwood.wfcore.integration.combinedassault.rail;

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;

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
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;
import com.norwood.wfcore.WFCore;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.abilities;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.any;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.blocks;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.controller;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.frames;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** GregTech stations over CombinedAssault's track; touch only while {@link #isLoaded}. */
public final class RailStations {

    public static MachineEntry<MultiblockMachineDefinition> LOADER;

    private RailStations() {}

    public static boolean isLoaded() {
        return ModList.get().isLoaded("combinedassault");
    }

    public static void init() {
        LOADER = WF_MACHINES.multiblock("rail_loader", RailLoaderMachine::new)
                .langValue("Wagon Loader")
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .hasBER(false)
                .appearanceBlock(GTBlocks.CASING_STEEL_SOLID)
                .tooltips(Component.translatable("wfcore.machine.rail_loader.tooltip"))
                .pattern(definition -> {
                    var pattern = MultiblockPatternBuilder.start(
                            RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.FRONT);
                    for (String[] slice : RailLoaderMachine.SLICES) {
                        pattern.slice(slice);
                    }
                    return pattern
                            .where('C', controller(blocks(definition.getBlock())))
                            .where('S', blocks(GTBlocks.CASING_STEEL_SOLID.get())
                                    .or(abilities(PartAbility.INPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1))
                                    .or(abilities(PartAbility.IMPORT_ITEMS).setMinGlobalLimited(1).setPreviewCount(1)))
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
    }
}
