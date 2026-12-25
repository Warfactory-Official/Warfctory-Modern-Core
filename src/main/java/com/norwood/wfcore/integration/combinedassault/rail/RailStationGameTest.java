package com.norwood.wfcore.integration.combinedassault.rail;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.norwood.wfcore.WFCore;
import com.wf.combinedassault.rail.RailLevel;
import com.wf.combinedassault.rail.car.RailCar;
import com.wf.combinedassault.rail.gametest.TrainGameTest;
import com.wf.wflib.testkit.api.ForcedChunks;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class RailStationGameTest {

    private static Block frame() {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gtceu", "steel_frame"));
    }

    /** {@code front}: from the track to the controller. Hatch and bus take two footings on the controller's side. */
    static RailLoaderMachine build(ServerLevel level, BlockPos middle, Direction front) {
        BlockPos controller = middle.relative(front, 3).above(2).relative(front.getClockWise());
        for (int z = 0; z < RailLoaderMachine.SLICES.length; z++) {
            for (int y = 0; y < RailLoaderMachine.SLICES[z].length; y++) {
                for (int x = 0; x < RailLoaderMachine.SLICES[z][y].length(); x++) {
                    BlockPos at = middle.relative(front, x - 3).above(y).relative(front.getClockWise(), z - 2);
                    BlockState state = switch (RailLoaderMachine.SLICES[z][y].charAt(x)) {
                        case 'S' -> x == 6 && y == 0 && z == 0 ? facing(GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock(), front)
                                : x == 6 && y == 0 && z == 4 ? facing(GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock(), front)
                                : GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        case 'F' -> frame().defaultBlockState();
                        case 'G' -> GTBlocks.CASING_STEEL_GEARBOX.getDefaultState();
                        case 'P' -> GTBlocks.CASING_STEEL_PIPE.getDefaultState();
                        case 'B' -> GTBlocks.CASING_BRONZE_BRICKS.getDefaultState();
                        default -> null;
                    };
                    if (state != null) {
                        level.setBlockAndUpdate(at, state);
                    }
                }
            }
        }
        level.setBlockAndUpdate(controller, facing(RailStations.LOADER.getBlock(), front));
        return (RailLoaderMachine) level.getBlockEntity(controller);
    }

    private static BlockState facing(Block block, Direction front) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, front)
                : state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
    }

    @GameTest(template = "powerline_arena", timeoutTicks = 1200)
    public static void theLoaderFillsAWagonFromItsBus(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RailLevel rail = RailLevel.get(level);
        Vec3 from = TrainGameTest.lane(helper, 1);
        List<ChunkPos> chunks = ForcedChunks.along(from.add(-8, 0, 0), from.add(8, 0, 60));
        ForcedChunks.set(level, chunks, true);
        BlockPos middle = BlockPos.containing(from.add(0, 0, 30));
        // WEST: mirrored if the pattern turned the wrong way round
        Direction front = Direction.WEST;
        BlockPos hatch = middle.relative(front, 3).relative(front.getClockWise(), -2), bus = middle.relative(front, 3).relative(front.getClockWise(), 2);
        int[] edge = new int[1];
        RailCar[] car = new RailCar[1];
        RailLoaderMachine[] loader = new RailLoaderMachine[1];
        helper.startSequence()
                .thenWaitUntil(ForcedChunks.ticking(level, chunks))
                .thenExecute(() -> {
                    edge[0] = TrainGameTest.lay(helper, from, 60);
                    loader[0] = build(level, middle, front);
                    car[0] = TrainGameTest.car(helper, "rail_wagon", from.add(0, 0.5, 30));
                })
                .thenWaitUntil(() -> helper.assertTrue(loader[0].isFormed(), "not formed"))
                .thenExecute(() -> {
                    helper.assertTrue(loader[0].middle().distanceTo(Vec3.atBottomCenterOf(middle)) < 1e-6, "chute at " + loader[0].middle());
                    helper.assertTrue(loader[0].machinery().stream().noneMatch(at -> level.getBlockState(at).isAir()), "hides air");
                    var items = level.getCapability(Capabilities.ItemHandler.BLOCK, bus, front);
                    helper.assertTrue(items.insertItem(0, new ItemStack(Items.RAW_IRON, 64), false).isEmpty(), "bus refused");
                })
                .thenExecuteAfter(80, () -> helper.assertTrue(car[0].countItem(Items.RAW_IRON) == 0, "loads without power"))
                .thenExecute(() -> {
                    var energy = GTCapabilityHelper.getEnergyContainer(level, hatch, front);
                    energy.changeEnergy(energy.getEnergyCapacity());
                })
                .thenWaitUntil(() -> helper.assertTrue(car[0].countItem(Items.RAW_IRON) == 64, "holds " + car[0].countItem(Items.RAW_IRON)))
                .thenExecute(() -> {
                    var energy = GTCapabilityHelper.getEnergyContainer(level, hatch, front);
                    helper.assertTrue(energy.getEnergyStored() < energy.getEnergyCapacity(), "cost nothing");
                    level.setBlockAndUpdate(middle.relative(front, -3).above(4).relative(front.getClockWise(), 2), Blocks.AIR.defaultBlockState());
                })
                .thenWaitUntil(() -> helper.assertTrue(!loader[0].isFormed(), "formed without a post"))
                .thenExecute(() -> car[0].discard())
                .thenWaitUntil(() -> helper.assertTrue(rail.trains().of(car[0].getUUID()) == null, "left behind"))
                .thenExecute(() -> {
                    helper.assertTrue(rail.remove(edge[0]), "track still held");
                    ForcedChunks.set(level, chunks, false);
                })
                .thenSucceed();
    }
}
