package com.norwood.wfcore.common.machine;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMachines;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class DrillRigGameTest {

    private static final int YIELD = 100;

    private static BlockState facing(Block block, Direction front) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, front) :
                state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
    }

    private static BlockPos cell(BlockPos controller, Direction front, int side, int y, int x) {
        return controller.relative(front, x - 7).above(y - 4).relative(front.getClockWise(), side - 8);
    }

    private static DrillRigMachine build(ServerLevel level, BlockPos controller, Direction front) {
        String[][] aisles = DrillRigStructure.AISLES;
        for (int side = 0; side < aisles.length; side++) {
            for (int y = 0; y < aisles[side].length; y++) {
                for (int x = 0; x < aisles[side][y].length(); x++) {
                    BlockState state = switch (aisles[side][y].charAt(x)) {
                        case 'A' -> GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        case 'B' -> x == 13 && y == 3 && side == 4 ? facing(GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock(), front) :
                                x == 13 && y == 3 && side == 5 ? facing(GTMachines.ITEM_EXPORT_BUS[GTValues.LV].getBlock(), front) :
                                        BuiltInRegistries.BLOCK.get(GTCEu.id("steel_frame")).defaultBlockState();
                        case 'C' -> GTBlocks.CASING_STEEL_GEARBOX.getDefaultState();
                        case 'D' -> GTBlocks.LIGHT_CONCRETE.getDefaultState();
                        case 'E' -> GTBlocks.CASING_STEEL_PIPE.getDefaultState();
                        case 'F' -> WFBlocks.DRILL_HEAD.getDefaultState();
                        case 'G' -> GTBlocks.CASING_GRATE.getDefaultState();
                        case 'M' -> facing(GTMachines.MUFFLER_HATCH[GTValues.LV].getBlock(), Direction.UP);
                        case 'S' -> facing(WFMachines.DRILL_RIG.getBlock(), front);
                        default -> null;
                    };
                    if (state != null) {
                        level.setBlockAndUpdate(cell(controller, front, side, y, x), state);
                    }
                }
            }
        }
        return (DrillRigMachine) level.getBlockEntity(controller);
    }

    @GameTest(template = "powerline_arena_wide", timeoutTicks = 200)
    public static void theRigFormsFacingEveryWay(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<DrillRigMachine> rigs = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Direction front = Direction.from2DDataValue(i);
            rigs.add(build(level, helper.absolutePos(new BlockPos(8, 40 + 24 * i, 8)), front));
        }
        helper.succeedWhen(() -> {
            for (DrillRigMachine rig : rigs) {
                helper.assertTrue(rig.isFormed(), rig.getFrontFacing() + " not formed");
                helper.assertTrue(rig.getHiddenBlocks().stream().noneMatch(at -> level.getBlockState(at).isAir()),
                        rig.getFrontFacing() + " hides air");
                helper.assertTrue(level.getBlockState(rig.getDrillHeadWorldPos()).is(WFBlocks.DRILL_HEAD.get()),
                        rig.getFrontFacing() + " head elsewhere");
            }
        });
    }

    @GameTest(template = "powerline_arena_wide", timeoutTicks = 700)
    public static void theRigMinesItsDeposit(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Direction front = Direction.SOUTH;
        BlockPos controller = helper.absolutePos(new BlockPos(8, 40, 8));
        DrillRigMachine rig = build(level, controller, front);
        BlockPos ore = rig.getDrillHeadWorldPos().below();
        level.setBlockAndUpdate(ore, WFBlocks.DEPOSIT.get().defaultBlockState());
        ((DepositBlockEntity) level.getBlockEntity(ore)).init(WFCore.id("iron_deposit"), YIELD);
        BlockPos power = cell(controller, front, 4, 3, 13), bus = cell(controller, front, 5, 3, 13);
        helper.succeedWhen(() -> {
            helper.assertTrue(rig.isFormed(), "not formed");
            var energy = GTCapabilityHelper.getEnergyContainer(level, power, front);
            energy.changeEnergy(energy.getEnergyCapacity() - energy.getEnergyStored());
            var raw = GTCapabilityHelper.getItemHandler(level, bus, front).getStackInSlot(0);
            int left = ((DepositBlockEntity) level.getBlockEntity(ore)).getRemainingYield();
            helper.assertTrue(raw.is(Items.RAW_IRON) && raw.getCount() >= 2, raw + " on the bus");
            helper.assertTrue(left == YIELD - raw.getCount(), left + " left of " + YIELD);
        });
    }
}
