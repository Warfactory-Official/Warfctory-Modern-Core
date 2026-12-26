package com.norwood.wfcore.common.machine;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.sync_system.SyncDataHolder;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.integration.warforge.WarforgeMachines;
import com.norwood.wfcore.radar.RadarDataStick;
import com.norwood.wfcore.radar.data.RadarScanData;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class MachineSyncGameTest {

    private static final String ARENA = "powerline_arena_wide";
    private static final BlockPos AT = new BlockPos(8, 40, 8);

    private static BlockState facing(Block block, Direction front) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, front) :
                state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
    }

    private static <T extends MetaMachine> T place(GameTestHelper helper, Block block) {
        BlockPos pos = helper.absolutePos(AT);
        helper.getLevel().setBlockAndUpdate(pos, facing(block, Direction.SOUTH));
        @SuppressWarnings("unchecked")
        T machine = (T) helper.getLevel().getBlockEntity(pos);
        return machine;
    }

    private static Set<?> dirtyFields(MetaMachine machine) {
        try {
            Field field = SyncDataHolder.class.getDeclaredField("dirtySyncFields");
            field.setAccessible(true);
            return (Set<?>) field.get(machine.getSyncDataHolder());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void assertSent(GameTestHelper helper, MetaMachine machine, Runnable change, String... fields) {
        Set<?> dirty = dirtyFields(machine);
        dirty.clear();
        change.run();
        for (String field : fields) {
            helper.assertTrue(dirty.contains(field), field + " not sent");
        }
    }

    @GameTest(template = ARENA)
    public static void thePrinterSendsWorking(GameTestHelper helper) {
        PrinterMachine printer = place(helper, WFMachines.PRINTER.getBlock());
        helper.runAfterDelay(2, () -> {
            UUID scan = UUID.randomUUID();
            RadarScanData.get(helper.getLevel()).addScan(scan, new ArrayList<>());
            ItemStack stick = GTItems.TOOL_DATA_STICK.asStack();
            RadarDataStick.writeScan(stick, scan);
            printer.dataInv.storage.setStackInSlot(0, stick);
            printer.paperInv.storage.setStackInSlot(0, new ItemStack(Items.PAPER, PrinterMachine.PAPER_PER_BOOK));
            printer.energyContainer.changeEnergy(printer.energyContainer.getEnergyCapacity());
            assertSent(helper, printer, printer::tickPrinter, "working");
            printer.paperInv.storage.setStackInSlot(0, ItemStack.EMPTY);
            assertSent(helper, printer, printer::tickPrinter, "working");
            RadarScanData.get(helper.getLevel()).removeScan(scan);
            helper.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void theRadarSendsItsSessionAndState(GameTestHelper helper) {
        RadarMachine radar = place(helper, WFMachines.RADAR.getBlock());
        radar.voltageTier = radar.profile.minTier();
        assertSent(helper, radar, radar::initiateSession, "sessionTargets", "sessionTargetCount");
        assertSent(helper, radar, radar::cancelSession, "sessionTargets", "sessionTargetCount");
        radar.isActive = true;
        radar.scanProgress = 5;
        radar.animAdvancing = false;
        assertSent(helper, radar, radar::stopScan, "isActive", "scanProgress", "animAdvancing");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void theLauncherSendsItsOrders(GameTestHelper helper) {
        MissileLauncherMachine launcher = place(helper, WFMachines.MISSILE_LAUNCHER.getBlock());
        assertSent(helper, launcher, () -> launcher.setTargetX(100), "targetX", "hasTarget");
        assertSent(helper, launcher, () -> launcher.setTargetZ(200), "targetZ");
        assertSent(helper, launcher, () -> launcher.setTargetY(70), "targetY");
        assertSent(helper, launcher, () -> launcher.setTargetXZFromMap(1, 2), "targetX", "targetY", "targetZ");
        assertSent(helper, launcher, () -> launcher.setAttackProfileName("LOFT"), "attackProfile");
        assertSent(helper, launcher, () -> launcher.setAttackDirectionName("NE"), "attackDirection");
        assertSent(helper, launcher, () -> launcher.setApproachJoinCap(100), "approachJoinCap");

        CompoundTag missile = new CompoundTag();
        missile.putString("Id", "wflib:missile");
        missile.putInt("Count", 1);
        ListTag missiles = new ListTag();
        missiles.add(missile);
        CompoundTag stock = new CompoundTag();
        stock.put("Missiles", missiles);
        launcher.setAvailability(stock);
        assertSent(helper, launcher, () -> launcher.selectMissile("wflib:missile"), "selectedMissileId");

        launcher.cooldown = 1;
        launcher.launchedMissileId = "wflib:missile";
        assertSent(helper, launcher, launcher::tickLauncher, "cooldown", "launchedMissileId");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void theReinforcerSendsItsSwitch(GameTestHelper helper) {
        ChunkReinforcerMachine reinforcer = place(helper, WarforgeMachines.CHUNK_REINFORCER_LV.getBlock());
        assertSent(helper, reinforcer, () -> reinforcer.setWorkingEnabled(false), "isWorkingEnabled");
        helper.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void theTransformerSendsItsReadout(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Direction front = Direction.SOUTH;
        BlockPos controller = helper.absolutePos(AT);
        Direction right = front.getClockWise();
        BlockPos input = controller.relative(right, -1), output = controller.relative(right);
        for (int side = -1; side <= 1; side++) {
            for (int up = -1; up <= 1; up++) {
                for (int back = 0; back < 3; back++) {
                    level.setBlockAndUpdate(controller.relative(right, side).above(up).relative(front, -back),
                            WFBlocks.ALUMINIUM_SHEET_CASING.get().defaultBlockState());
                }
            }
        }
        level.setBlockAndUpdate(input, facing(GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock(), front));
        level.setBlockAndUpdate(output, facing(GTMachines.ENERGY_OUTPUT_HATCH[GTValues.LV].getBlock(), front));
        LargeTransformerMachine transformer = place(helper, WFMachines.LARGE_TRANSFORMER.getBlock());
        helper.succeedWhen(() -> {
            helper.assertTrue(transformer.isFormed(), "not formed");
            var energy = GTCapabilityHelper.getEnergyContainer(level, input, front);
            assertSent(helper, transformer, () -> {
                energy.changeEnergy(energy.getEnergyCapacity());
                transformer.tickTransformer();
            }, "isActive", "convertedEUt");
            assertSent(helper, transformer, () -> transformer.setWorkingEnabled(false), "isWorkingEnabled");
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void theBlastFurnaceSendsItsSideChimneys(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Direction front = Direction.SOUTH;
        BlockPos controller = helper.absolutePos(AT);
        Direction right = front.getClockWise();
        String[][] aisles = {
                { "  D  ", "  D  ", "  D  ", "  D  ", "  D  ", " DDD " },
                { " CCC ", " D D ", " D D ", " D D ", " D D ", " D D " },
                { "  B  ", " BBB ", " BBB ", " BBB ", "  B  ", " DDD " },
                { " BBB ", "B   B", "B   B", "B   B", " BBB ", "  B  ", "  B  ", "  B  ", " BBB " },
                { " BBB ", "B   B", "B    ", "B   B", " B B ", " B B ", " B B ", " B B ", " B B " },
                { " BBB ", "B   B", "B   B", "B   B", " BBB ", "  B  ", "  B  ", "  B  ", " BBB " },
                { "  B  ", " BBB ", " BBB ", " BBB ", "  B  ", " DDD " },
                { " CCC ", " D D ", " D D ", " D D ", " D D ", " D D " },
                { "     ", "  D  ", "  D  ", "  D  ", "  D  ", " DDD " },
        };
        var fireboxes = new ArrayList<BlockPos>();
        for (int a = 0; a < aisles.length; a++) {
            for (int y = 0; y < aisles[a].length; y++) {
                for (int c = 0; c < 5; c++) {
                    BlockPos at = controller.relative(right, a - 4).above(y - 2).relative(front, c - 4);
                    switch (aisles[a][y].charAt(c)) {
                        case 'B', 'D' -> level.setBlockAndUpdate(at,
                                GTBlocks.CASING_PRIMITIVE_BRICKS.getDefaultState());
                        case 'C' -> fireboxes.add(at);
                    }
                }
            }
        }
        LargeBlastFurnaceMachine furnace = place(helper, WFMachines.LARGE_BLAST_FURNACE.getBlock());
        helper.succeedWhen(() -> {
            helper.assertTrue(furnace.isFormed(), "not formed");
            assertSent(helper, furnace, () -> {
                fireboxes.forEach(at -> level.setBlockAndUpdate(at, GTBlocks.FIREBOX_BRONZE.getDefaultState()));
                furnace.formStructure(LargeBlastFurnaceMachine.DEFAULT_STRUCTURE);
            }, "leftChimney", "rightChimney");
            helper.assertTrue(furnace.getSideChambers() == 2, furnace.getSideChambers() + " side chambers");
        });
    }
}
