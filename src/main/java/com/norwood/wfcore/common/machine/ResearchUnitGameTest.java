package com.norwood.wfcore.common.machine;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.machines.GTResearchMachines;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.api.research.Research;
import com.norwood.wfcore.api.research.ResearchRegistry;
import com.norwood.wfcore.common.data.WFMachines;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class ResearchUnitGameTest {

    private static final String STUDY = "gametest_study";
    private static final int RUNS = 2;

    private static BlockState facing(Block block, Direction front) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, front) :
                state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
    }

    /** Hatches in the front row, by distance clockwise from the controller. */
    private static ResearchUnitMachine build(ServerLevel level, BlockPos controller, Direction front) {
        String[][] slices = ResearchUnitMachine.SLICES;
        for (int side = 0; side < slices.length; side++) {
            for (int y = 0; y < slices[side].length; y++) {
                for (int x = 0; x < slices[side][y].length(); x++) {
                    BlockState state = switch (slices[side][y].charAt(x)) {
                        case 'S' -> x < 8 ? GTBlocks.CASING_STEEL_SOLID.getDefaultState() : switch (side - 4) {
                            case -2 -> facing(GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock(), front);
                            case -1 -> facing(GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock(), front);
                            case 1 -> facing(GTResearchMachines.COMPUTATION_HATCH_RECEIVER.getBlock(), front);
                            case 2 -> facing(GTMachines.AUTO_MAINTENANCE_HATCH.getBlock(), front);
                            default -> GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        };
                        case 'T' -> GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        case 'P' -> GTBlocks.CASING_STEEL_PIPE.getDefaultState();
                        case 'G' -> GTBlocks.CASING_STEEL_GEARBOX.getDefaultState();
                        case 'K' -> GTBlocks.COIL_CUPRONICKEL.getDefaultState();
                        case 'L' -> GTBlocks.CASING_TEMPERED_GLASS.getDefaultState();
                        case 'F' -> BuiltInRegistries.BLOCK.get(WFCore.id("galvanized_steel_frame")).defaultBlockState();
                        case 'C' -> facing(WFMachines.RESEARCH_UNIT.getBlock(), front);
                        default -> null;
                    };
                    if (state != null) {
                        level.setBlockAndUpdate(controller.relative(front, x - 8).above(y - 1)
                                .relative(front.getClockWise(), side - 4), state);
                    }
                }
            }
        }
        return (ResearchUnitMachine) level.getBlockEntity(controller);
    }

    @GameTest(template = "powerline_arena_wide", timeoutTicks = 200)
    public static void theLabFormsFacingEveryWay(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<ResearchUnitMachine> labs = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Direction front = Direction.from2DDataValue(i);
            BlockPos middle = helper.absolutePos(new BlockPos(8 + 12 * i, 3, 8));
            labs.add(build(level, middle.relative(front, 4), front));
        }
        helper.succeedWhen(() -> {
            for (ResearchUnitMachine lab : labs) {
                helper.assertTrue(lab.isFormed(), lab.getFrontFacing() + " not formed");
                helper.assertTrue(lab.getHiddenBlocks().stream().noneMatch(at -> level.getBlockState(at).isAir()),
                        lab.getFrontFacing() + " hides air");
            }
        });
    }

    @GameTest(template = "powerline_arena_wide", timeoutTicks = 600)
    public static void theLabFinishesAResearch(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Direction front = Direction.SOUTH;
        BlockPos controller = helper.absolutePos(new BlockPos(8, 3, 10));
        ResearchUnitMachine lab = build(level, controller, front);
        BlockPos foot = controller.below();
        BlockPos supply = foot.relative(front.getClockWise(), 1).relative(front, 2);
        BlockPos cable = supply.relative(front.getOpposite());
        level.setBlockAndUpdate(cable, GTBlocks.OPTICAL_PIPES[0].getDefaultState());
        level.setBlockAndUpdate(supply, GTMachines.CREATIVE_COMPUTATION_PROVIDER.getBlock().defaultBlockState());
        CompoundTag full = level.getBlockEntity(supply).saveWithFullMetadata(level.registryAccess());
        full.putInt("maxCWUt", 16);
        full.putBoolean("workingEnabled", true);
        level.getBlockEntity(supply).loadWithComponents(full, level.registryAccess());
        PipeBlockEntity<?, ?> pipe = (PipeBlockEntity<?, ?>) level.getBlockEntity(cable);
        pipe.setConnection(front, true, false);
        pipe.setConnection(front.getOpposite(), true, false);
        ResearchRegistry.register(Research.builder(STUDY).runs(RUNS).cwuPerRun(40).ticksPerRun(20).eut(30)
                .itemPerRun(new ItemStack(Items.PAPER, 3)).build());
        BlockPos power = foot.relative(front.getClockWise(), -2), bus = foot.relative(front.getClockWise(), -1);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(lab.isFormed(), "not formed"))
                .thenExecute(() -> {
                    helper.assertTrue(lab instanceof IMuiMachine, "no screen");
                    GTCapabilityHelper.getItemHandler(level, bus, front).insertItem(0, new ItemStack(Items.PAPER, 10), false);
                    helper.assertTrue(lab.enqueue(STUDY), "refused");
                })
                .thenWaitUntil(() -> {
                    var energy = GTCapabilityHelper.getEnergyContainer(level, power, front);
                    energy.changeEnergy(energy.getEnergyCapacity() - energy.getEnergyStored());
                    helper.assertTrue(lab.getResearchState().isComplete(STUDY), "at " + lab.getRunStatus());
                })
                .thenExecute(() -> {
                    int left = GTCapabilityHelper.getItemHandler(level, bus, front).getStackInSlot(0).getCount();
                    ResearchRegistry.unregister(STUDY);
                    helper.assertTrue(left == 10 - 3 * RUNS, left + " paper left");
                })
                .thenSucceed();
    }
}
