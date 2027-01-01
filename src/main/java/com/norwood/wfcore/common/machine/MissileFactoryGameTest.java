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
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMaterials;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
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
    /** Columns of the apron. */
    private static final int POWER = 6, BUS = 5, MAINTENANCE = 4;

    private static BlockState facing(Block block, Direction front) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, front) :
                state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
    }

    private static MissileFactoryMachine build(ServerLevel level, BlockPos controller, Direction front) {
        level.setBlockAndUpdate(controller, facing(WFMachines.MISSILE_FACTORY.getBlock(), front));
        MissileFactoryMachine factory = (MissileFactoryMachine) level.getBlockEntity(controller);
        for (int z = 0; z < MissileBuildingStructure.LENGTH; z++) {
            for (int y = 0; y < MissileBuildingStructure.HEIGHT; y++) {
                for (int x = 0; x < MissileBuildingStructure.WIDTH; x++) {
                    BlockState state = switch (MissileBuildingStructure.SLICES[z][y].charAt(x)) {
                        case MissileBuildingStructure.APRON -> switch (x) {
                            case POWER -> facing(GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock(), front);
                            case BUS -> facing(GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock(), front);
                            case MAINTENANCE -> facing(GTMachines.AUTO_MAINTENANCE_HATCH.getBlock(), front);
                            default -> WFBlocks.CONCRETE_BASE.getDefaultState();
                        };
                        case MissileBuildingStructure.FLOOR -> WFBlocks.CONCRETE_BASE.getDefaultState();
                        case MissileBuildingStructure.COLUMN -> WFBlocks.REINFORCED_STAINLESS_CASING.getDefaultState();
                        case MissileBuildingStructure.BEAM, MissileBuildingStructure.PLINTH -> WFBlocks.GALVANIZED_STEEL_CASING.getDefaultState();
                        case MissileBuildingStructure.WALL -> WFBlocks.ALUMINIUM_SHEET_CASING.getDefaultState();
                        case MissileBuildingStructure.ROOF -> ChemicalHelper.getBlock(TagPrefix.frameGt, WFMaterials.GalvanizedSteel).defaultBlockState();
                        case MissileBuildingStructure.DECK -> GTBlocks.CASING_GRATE.getDefaultState();
                        default -> null;
                    };
                    if (state != null) {
                        level.setBlockAndUpdate(factory.cell(z, y, x), state);
                    }
                }
            }
        }
        return factory;
    }

    /** LV, 1 A, for good: the hall goes on working when the test is over. */
    private static void power(ServerLevel level, BlockPos at) {
        level.setBlockAndUpdate(at, GTMachines.CREATIVE_ENERGY.getBlock().defaultBlockState());
        BlockEntity source = level.getBlockEntity(at);
        CompoundTag tag = source.saveWithoutMetadata(level.registryAccess());
        tag.putLong("voltage", GTValues.V[GTValues.LV]);
        tag.putInt("amps", 1);
        tag.putBoolean("source", true);
        tag.putBoolean("workingEnabled", true);
        source.loadWithComponents(tag, level.registryAccess());
    }

    /** Also the way to see the build animation: {@code /test run builds_missile_in_sight} makes four, one after the other. */
    @GameTest(template = "powerline_arena_wide", timeoutTicks = BUILD_TICKS + 200)
    public static void buildsMissileInSight(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Direction front = Direction.WEST;
        MissileFactoryMachine factory = build(level, helper.absolutePos(new BlockPos(6, 2, 3)), front);
        power(level, factory.cell(0, 0, POWER).relative(front));
        GTCapabilityHelper.getItemHandler(level, factory.cell(0, 0, BUS), front).insertItem(0, new ItemStack(Items.IRON_INGOT, 64), false);
        int[] most = new int[1];
        helper.onEachTick(() -> {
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
            helper.assertTrue(factory.getBuildProgress() <= MissileFactoryMachine.PROGRESS_STEP, "still shown at " + factory.getBuildProgress());
        });
    }
}
