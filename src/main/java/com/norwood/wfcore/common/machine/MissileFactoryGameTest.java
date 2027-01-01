package com.norwood.wfcore.common.machine;

import java.util.UUID;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.bombcore.BombConfig;
import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.common.data.WFMissiles;
import com.norwood.wfcore.common.data.WFRecipeTypes;
import com.norwood.wfcore.reactor.ReactorTestRig;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMaterials;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class MissileFactoryGameTest {

    private static final BlockPos AT = new BlockPos(5, 3, 5);

    @GameTest(template = ReactorTestRig.ARENA)
    public static void smallNukesStopAtTheLimit(GameTestHelper helper) {
        helper.setBlock(AT, WFMachines.MISSILE_FACTORY.getBlock().defaultBlockState());
        helper.setBlock(AT.east(3), WFMachines.MISSILE_FACTORY.getBlock().defaultBlockState());
        MissileFactoryMachine a = helper.getBlockEntity(AT);
        MissileFactoryMachine b = helper.getBlockEntity(AT.east(3));
        UUID owner = UUID.randomUUID();
        a.setOwnerUUID(owner);
        b.setOwnerUUID(owner);
        GTRecipe nuke = WFRecipeTypes.MISSILE_FACTORY.recipeBuilder(WFCore.id("nuke_limit_test"))
                .outputItems(WFMissiles.MININUKE.asStack()).duration(20).EUt(2).build();
        int limit = BombConfig.SMALL_NUKES.get();
        for (int i = 0; i < limit; i++) {
            helper.assertTrue(a.beforeWorking(nuke), "refused below the limit: " + i);
            a.missileStore.storage.insertItem(0, WFMissiles.MININUKE.asStack(), false);
        }
        helper.assertFalse(a.beforeWorking(nuke), "own factory went over the limit");
        helper.assertFalse(b.beforeWorking(nuke), "a second factory went over the limit");
        helper.assertFalse(a.extractMissile("wfcore:missile_mininuke").isEmpty(), "nothing to launch");
        helper.assertTrue(b.beforeWorking(nuke), "a launch freed no place");
        helper.assertFalse(a.beforeWorking(nuke), "a nuke in production is not counted");
        b.onMachineDestroyed();
        helper.assertTrue(a.beforeWorking(nuke), "a lost factory kept its count");
        helper.succeed();
    }

    private static final int BUILD_TICKS = 1200;

    private static BlockState facing(Block block, Direction front) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, front) :
                state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
    }

    private static BlockPos cell(BlockPos controller, Direction front, int side, int y, int x) {
        return controller.relative(front, x - 16).above(y).relative(front.getClockWise(), side - 8);
    }

    private static MissileFactoryMachine build(ServerLevel level, BlockPos controller, Direction front) {
        String[][] aisles = MissileBuildingStructure.AISLES;
        for (int side = 0; side < aisles.length; side++) {
            for (int y = 0; y < aisles[side].length; y++) {
                for (int x = 0; x < aisles[side][y].length(); x++) {
                    boolean face = y == 0 && x == 16;
                    BlockState state = switch (aisles[side][y].charAt(x)) {
                        case 'A' -> face && side == 7 ? facing(GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock(), front) :
                                face && side == 9 ? facing(GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock(), front) :
                                face && side == 6 ? facing(GTMachines.AUTO_MAINTENANCE_HATCH.getBlock(), front) :
                                        WFBlocks.GALVANIZED_STEEL_CASING.getDefaultState();
                        case 'B' -> WFBlocks.CONCRETE_BASE.getDefaultState();
                        case 'C' -> WFBlocks.GALVANIZED_STEEL_CASING.getDefaultState();
                        case 'D' -> WFBlocks.REINFORCED_STAINLESS_CASING.getDefaultState();
                        case 'E' -> ChemicalHelper.getBlock(TagPrefix.frameGt, WFMaterials.GalvanizedSteel).defaultBlockState();
                        case 'F' -> ChemicalHelper.getBlock(TagPrefix.frameGt, GTMaterials.BlackSteel).defaultBlockState();
                        case 'G' -> GTBlocks.METAL_SHEETS.get(DyeColor.LIGHT_GRAY).getDefaultState();
                        case 'S' -> facing(WFMachines.MISSILE_FACTORY.getBlock(), front);
                        default -> null;
                    };
                    if (state != null) {
                        level.setBlockAndUpdate(cell(controller, front, side, y, x), state);
                    }
                }
            }
        }
        return (MissileFactoryMachine) level.getBlockEntity(controller);
    }

    /** Also the way to see the build animation: {@code /test run builds_missile_in_sight}, 40 blocks up. */
    @GameTest(template = "powerline_arena_wide", timeoutTicks = BUILD_TICKS + 200)
    public static void buildsMissileInSight(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Direction front = Direction.SOUTH;
        BlockPos controller = helper.absolutePos(new BlockPos(8, 40, 16));
        MissileFactoryMachine factory = build(level, controller, front);
        BlockPos power = cell(controller, front, 7, 0, 16), bus = cell(controller, front, 9, 0, 16);
        helper.assertTrue(factory.padPos().equals(cell(controller, front, 8, 2, 8)), "pad at " + factory.padPos());
        for (int y = 2; y < MissileBuildingStructure.AISLES[0].length; y++) {
            for (BlockPos at : BlockPos.betweenClosed(cell(controller, front, 7, y, 7), cell(controller, front, 9, y, 9))) {
                helper.assertTrue(level.getBlockState(at).isAir(), "no room for a missile at " + at);
            }
        }
        boolean[] fed = new boolean[1];
        int[] most = new int[1];
        helper.onEachTick(() -> {
            if (!factory.isFormed()) {
                return;
            }
            if (!fed[0]) {
                fed[0] = true;
                GTCapabilityHelper.getItemHandler(level, bus, front).insertItem(0, new ItemStack(Items.IRON_INGOT, 16), false);
            }
            var energy = GTCapabilityHelper.getEnergyContainer(level, power, front);
            energy.changeEnergy(energy.getEnergyCapacity() - energy.getEnergyStored());
            int progress = factory.getRecipeLogic().getProgress();
            helper.assertTrue(Math.abs(progress - factory.getBuildProgress()) <= MissileFactoryMachine.PROGRESS_STEP || progress == 0,
                    "clients are at " + factory.getBuildProgress() + " of " + progress);
            most[0] = Math.max(most[0], factory.getBuildProgress());
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(factory.isFormed(), "not formed");
            helper.assertTrue(factory.storedCount() == 1, factory.storedCount() + " missiles, " + factory.getRecipeLogic().getStatus() +
                    " at " + factory.getRecipeLogic().getProgress());
            helper.assertTrue(most[0] >= BUILD_TICKS - MissileFactoryMachine.PROGRESS_STEP, "clients saw it up to " + most[0]);
            helper.assertTrue(factory.getBuildProgress() == 0, "still shown at " + factory.getBuildProgress());
        });
    }
}
