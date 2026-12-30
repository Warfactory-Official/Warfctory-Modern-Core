package com.norwood.wfcore.common.machine;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntToLongFunction;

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

    private static final Direction FRONT = Direction.SOUTH;
    private static final List<String> READOUTS = List.of("isActive", "convertedEUt", "status", "temperatureDeciK",
            "etaPermille", "heatInCenti", "heatOutCenti");

    private record Transformer(LargeTransformerMachine machine, BlockPos input, BlockPos output) {}

    private static Transformer transformer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos controller = helper.absolutePos(AT);
        Direction right = FRONT.getClockWise();
        BlockPos input = controller.relative(right, -1), output = controller.relative(right);
        for (int side = -1; side <= 1; side++) {
            for (int up = -1; up <= 1; up++) {
                for (int back = 0; back < 3; back++) {
                    level.setBlockAndUpdate(controller.relative(right, side).above(up).relative(FRONT, -back),
                            WFBlocks.ALUMINIUM_SHEET_CASING.get().defaultBlockState());
                }
            }
        }
        level.setBlockAndUpdate(input, facing(GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock(), FRONT));
        level.setBlockAndUpdate(output, facing(GTMachines.ENERGY_OUTPUT_HATCH[GTValues.LV].getBlock(), FRONT));
        return new Transformer(place(helper, WFMachines.LARGE_TRANSFORMER.getBlock()), input, output);
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void theTransformerSendsItsReadout(GameTestHelper helper) {
        Transformer built = transformer(helper);
        LargeTransformerMachine transformer = built.machine;
        helper.succeedWhen(() -> {
            helper.assertTrue(transformer.isFormed(), "not formed");
            var energy = GTCapabilityHelper.getEnergyContainer(helper.getLevel(), built.input, FRONT);
            // Idle long enough for the next change to be due
            sends(built, helper.getLevel(), 20, i -> 0);
            assertSent(helper, transformer, () -> {
                energy.changeEnergy(energy.getEnergyCapacity());
                transformer.tickTransformer();
            }, "isActive", "convertedEUt");
            assertSent(helper, transformer, () -> transformer.setWorkingEnabled(false), "isWorkingEnabled");
        });
    }

    /** Ticks of {@code ticks} that send a readout, the input holding {@code fed} EU. */
    private static int sends(Transformer built, ServerLevel level, int ticks, IntToLongFunction fed) {
        var input = GTCapabilityHelper.getEnergyContainer(level, built.input, FRONT);
        var output = GTCapabilityHelper.getEnergyContainer(level, built.output, FRONT);
        Set<?> dirty = dirtyFields(built.machine);
        int sends = 0;
        for (int i = 0; i < ticks; i++) {
            input.changeEnergy(fed.applyAsLong(i) - input.getEnergyStored());
            output.changeEnergy(-output.getEnergyStored());
            dirty.clear();
            built.machine.tickTransformer();
            if (READOUTS.stream().anyMatch(dirty::contains)) sends++;
        }
        return sends;
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void theTransformerSendsItsReadoutTwiceASecondAtMost(GameTestHelper helper) {
        Transformer built = transformer(helper);
        helper.succeedWhen(() -> {
            helper.assertTrue(built.machine.isFormed(), "not formed");
            ServerLevel level = helper.getLevel();
            sends(built, level, 20, i -> 0);
            int idle = sends(built, level, 100, i -> 0);
            helper.assertTrue(idle == 0, "idle sent " + idle);
            // A different load every tick
            int loaded = sends(built, level, 100, i -> 100 + i % 7);
            helper.assertTrue(loaded >= 9 && loaded <= 10, "loaded sent " + loaded);
            sends(built, level, 20, i -> 0);
            idle = sends(built, level, 100, i -> 0);
            helper.assertTrue(idle == 0, "idle again sent " + idle);
        });
    }
}
