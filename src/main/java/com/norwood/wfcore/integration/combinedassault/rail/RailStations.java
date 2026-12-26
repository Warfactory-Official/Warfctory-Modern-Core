package com.norwood.wfcore.integration.combinedassault.rail;

import java.util.function.Supplier;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.ModList;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.MachineInstanceFactory;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.multiblock.pattern.MultiblockPatternBuilder;
import com.gregtechceu.gtceu.api.multiblock.MultiPredicate;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.api.registry.registrate.entry.GTRecipeTypeEntry;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.VehicleFactoryRecipes;
import com.tterrag.registrate.util.entry.BlockEntry;
import org.jetbrains.annotations.Nullable;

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
    public static MachineEntry<MultiblockMachineDefinition> CHARGER;
    public static MachineEntry<MultiblockMachineDefinition> SHOP;

    /** @param hatches lowest tier of its energy hatches */
    private record Grade(BlockEntry<? extends Block> casing, String texture, MaterialRegistryEntry frame,
                         BlockEntry<? extends Block> gearbox, BlockEntry<? extends Block> pipe, int hatches) {}

    private static final Grade STEEL = new Grade(GTBlocks.CASING_STEEL_SOLID, "machine_casing_solid_steel", GTMaterials.Steel,
            GTBlocks.CASING_STEEL_GEARBOX, GTBlocks.CASING_STEEL_PIPE, GTValues.ULV);
    private static final Grade STAINLESS = new Grade(GTBlocks.CASING_STAINLESS_CLEAN, "machine_casing_clean_stainless_steel",
            GTMaterials.StainlessSteel, GTBlocks.CASING_TITANIUM_GEARBOX, GTBlocks.CASING_TITANIUM_PIPE, GTValues.EV);

    static final ResourceLocation SUBSTATION = ResourceLocation.fromNamespaceAndPath("combinedassault", "rail_substation");

    private RailStations() {}

    public static boolean isLoaded() {
        return ModList.get().isLoaded("combinedassault");
    }

    public static void init() {
        LOADER = station("rail_loader", "Wagon Loader", RailLoaderMachine::new, RailLoaderMachine.SLICES, STEEL,
                () -> abilities(PartAbility.IMPORT_ITEMS).setMinGlobalLimited(1), null);
        UNLOADER = station("rail_unloader", "Wagon Unloader", RailUnloaderMachine::new, RailUnloaderMachine.SLICES, STEEL,
                () -> abilities(PartAbility.EXPORT_ITEMS).setMinGlobalLimited(1), null);
        FLUID = station("rail_fluid", "Tank Car Station", RailFluidMachine::new, RailFluidMachine.SLICES, STEEL,
                () -> abilities(PartAbility.IMPORT_FLUIDS_1X, PartAbility.EXPORT_FLUIDS_1X).setMinGlobalLimited(1).setMaxGlobalLimited(1), null);
        CRANE = station("rail_crane", "Gantry Crane", RailCraneMachine::new, RailCraneMachine.slices(2), STEEL, null, null);
        CHARGER = station("rail_charger", "Charging Station", RailChargerMachine::new, RailChargerMachine.SLICES, STAINLESS, null, null);
        SHOP = station("rail_shop", "Rail Workshop", RailShopMachine::new, RailShopMachine.SLICES, STEEL,
                () -> abilities(PartAbility.IMPORT_ITEMS).setMinGlobalLimited(1).or(abilities(PartAbility.IMPORT_FLUIDS).setMaxGlobalLimited(1)),
                VehicleFactoryRecipes.RAIL_SHOP);
    }

    /** @param cargo built with the pattern: abilities() caches its hatch list, incomplete during registration */
    private static MachineEntry<MultiblockMachineDefinition> station(String name, String title,
                                                                     MachineInstanceFactory<? extends MultiblockControllerMachine> machine,
                                                                     String[][] slices, Grade grade,
                                                                     @Nullable Supplier<MultiPredicate> cargo,
                                                                     @Nullable GTRecipeTypeEntry recipes) {
        boolean bays = name.equals("rail_crane");
        var station = WF_MACHINES.multiblock(name, machine);
        if (recipes != null) {
            station.recipeType(recipes).regressWhenWaiting(false);
        }
        return station
                .langValue(title)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .hasBER(false)
                .appearanceBlock(grade.casing)
                .tooltips(Component.translatable("wfcore.machine." + name + ".tooltip"))
                .pattern(definition -> {
                    var pattern = MultiblockPatternBuilder.start(
                            RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.FRONT);
                    for (int k = 0; k < slices.length; k++) {
                        pattern.sliceRepeatable(bays && RailCraneMachine.repeated(k) ? 0 : 1, 1, slices[k]);
                    }
                    if (bays) {
                        pattern.sliceStrategy(new RailCraneMachine.Bays());
                    }
                    MultiPredicate footing = blocks(grade.casing.get())
                            .or(blocks(PartAbility.INPUT_ENERGY.getBlockRange(grade.hatches, GTValues.MAX).toArray(Block[]::new)).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1));
                    return pattern
                            .where('C', controller(blocks(definition.getBlock())))
                            .where('S', cargo == null ? footing : footing.or(cargo.get().setPreviewCount(1)))
                            .where('A', blocks(GTBlocks.CASING_ALUMINIUM_FROSTPROOF.get()))
                            .where('#', air())
                            .where('T', blocks(grade.casing.get()))
                            .where('F', frames(grade.frame))
                            .where('G', blocks(grade.gearbox.get()))
                            .where('P', blocks(grade.pipe.get()))
                            .where('B', blocks(GTBlocks.CASING_BRONZE_BRICKS.get()))
                            .where('N', blocks(GTBlocks.CASING_TITANIUM_STABLE.get()))
                            .where('L', blocks(GTBlocks.BATTERY_LAPOTRONIC_EV.get()))
                            .where('V', blocks(GTBlocks.CASING_GRATE.get()))
                            .where(' ', any())
                            .build();
                })
                .workableCasingModel(GTCEu.id("block/casings/solid/" + grade.texture),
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
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("rail_shop"), SHOP.asStack(), "CMC", "GHG", "PAP",
                'C', CustomTags.LV_CIRCUITS, 'M', GTItems.ELECTRIC_PISTON_LV,
                'G', new MaterialEntry(TagPrefix.gear, GTMaterials.Steel),
                'H', GTMachines.HULL[GTValues.LV].asStack(),
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Steel),
                'A', GTItems.ROBOT_ARM_LV);
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("rail_charger"), CHARGER.asStack(), "CMC", "GHG", "PMP",
                'C', CustomTags.EV_CIRCUITS, 'M', GTItems.ELECTRIC_PISTON_EV,
                'G', new MaterialEntry(TagPrefix.gear, GTMaterials.Titanium),
                'H', GTMachines.HULL[GTValues.EV].asStack(),
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Titanium));
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("rail_substation"), new ItemStack(BuiltInRegistries.ITEM.get(SUBSTATION)), "CWC", "PTP", "PWP",
                'C', CustomTags.EV_CIRCUITS, 'W', new MaterialEntry(TagPrefix.cableGtSingle, GTMaterials.Aluminium),
                'T', GTMachines.TRANSFORMER[GTValues.EV].asStack(),
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Titanium));
    }
}
