package com.norwood.wfcore.sensor;

import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMachines;
import com.wf.wflib.recon.api.Band;
import com.wf.wflib.recon.api.ContactClass;
import com.wf.wflib.recon.api.Plot;
import com.wf.wflib.recon.api.ReconNet;
import com.wf.wflib.recon.api.SeismicEvents;
import com.wf.wflib.recon.api.SourceIds;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class SensorStationGameTest {

    private static final String ARENA = "powerline_arena_wide";
    private static final Direction FRONT = Direction.SOUTH;

    private static BlockState facing(Block block) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, FRONT) :
                state.setValue(BlockStateProperties.HORIZONTAL_FACING, FRONT);
    }

    private record Built<T extends SensorStationMachine>(T station, BlockPos hatch) {

        void power(ServerLevel level) {
            var energy = GTCapabilityHelper.getEnergyContainer(level, hatch, FRONT);
            energy.changeEnergy(energy.getEnergyCapacity() - energy.getEnergyStored());
        }

        void warmUp(GameTestHelper helper) {
            for (int i = 0; i < station.getStartTicks(); i++) {
                power(helper.getLevel());
                station.tick();
            }
            helper.assertValueEqual(station.getStatus(), SensorStationMachine.Status.ONLINE, "started");
        }
    }

    /** @param pipes of a shaft, from the top */
    @SuppressWarnings("unchecked")
    private static <T extends SensorStationMachine> Built<T> build(GameTestHelper helper, String[][] slices, int column, int layer,
                                                                   Block controllerBlock, Block housing, int tier, int height, int pipes) {
        ServerLevel level = helper.getLevel();
        BlockPos controller = helper.absolutePos(new BlockPos(8, height, 10)), hatch = null;
        int inputs = 0, first = 0;
        while (slices[first][layer].charAt(column) != 'S') {
            first++;
        }
        for (int slice = 0; slice < slices.length; slice++) {
            String[] rows = slices[slice];
            int shaft = 0;
            for (int y = rows.length - 1; y >= 0; y--) {
                for (int x = 0; x < rows[y].length(); x++) {
                    BlockPos pos = controller.relative(FRONT.getClockWise(), x - column).above(y - layer).relative(FRONT.getOpposite(), slice - first);
                    BlockState state = switch (rows[y].charAt(x)) {
                        case 'B' -> WFBlocks.CONCRETE_BASE.getDefaultState();
                        case 'P' -> shaft++ < pipes ? GTBlocks.CASING_STEEL_PIPE.getDefaultState() : null;
                        case 'F' -> BuiltInRegistries.BLOCK.get(WFCore.id("galvanized_steel_frame")).defaultBlockState();
                        case 'A' -> WFBlocks.ALUMINIUM_SHEET_CASING.getDefaultState();
                        case 'C' -> WFBlocks.CONDENSED_CABLES.getDefaultState();
                        case 'G' -> WFBlocks.GALVANIZED_STEEL_CASING.getDefaultState();
                        case 'H' -> housing.defaultBlockState();
                        case 'T' -> GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        case 'S' -> facing(controllerBlock);
                        case 'K' -> switch (inputs++) {
                            case 0 -> facing(GTMachines.ENERGY_INPUT_HATCH[tier].getBlock());
                            case 1 -> facing(GTMachines.AUTO_MAINTENANCE_HATCH.getBlock());
                            default -> housing.defaultBlockState();
                        };
                        default -> null;
                    };
                    if (state != null) {
                        level.setBlockAndUpdate(pos, state);
                        hatch = state.is(GTMachines.ENERGY_INPUT_HATCH[tier].getBlock()) ? pos : hatch;
                    }
                }
            }
        }
        return new Built<>((T) level.getBlockEntity(controller), hatch);
    }

    private static Built<SeismicStationMachine> seismic(GameTestHelper helper, int height, int pipes) {
        return build(helper, SeismicStationMachine.SLICES, SeismicStationMachine.COLUMN, SeismicStationMachine.LAYER,
                WFMachines.SEISMIC_STATION.getBlock(), WFBlocks.ALUMINIUM_SHEET_CASING.get(), GTValues.LV, height, pipes);
    }

    private static Built<ThermalStationMachine> thermal(GameTestHelper helper, int height) {
        return build(helper, ThermalStationMachine.SLICES, ThermalStationMachine.COLUMN, ThermalStationMachine.LAYER,
                WFMachines.THERMAL_STATION.getBlock(), WFBlocks.BOLTABLE_CASING_BOLTED.get(), GTValues.LV, height, 0);
    }

    private static Built<RadarStationMachine> radar(GameTestHelper helper, int height) {
        return build(helper, RadarStationMachine.SLICES, RadarStationMachine.COLUMN, RadarStationMachine.LAYER,
                WFMachines.RADAR_STATION.getBlock(), WFBlocks.ALUMINIUM_SHEET_CASING.get(), GTValues.MV, height, 0);
    }

    private static Built<SonarStationMachine> sonar(GameTestHelper helper, int height) {
        return build(helper, SonarStationMachine.SLICES, SonarStationMachine.COLUMN, SonarStationMachine.LAYER,
                WFMachines.SONAR_STATION.getBlock(), WFBlocks.ALUMINIUM_SHEET_CASING.get(), GTValues.MV, height, 0);
    }

    /** A glass tank one block wider than the cage. */
    private static void flood(ServerLevel level, SonarStationMachine station) {
        int size = SonarStationMachine.SLICES.length, layers = SonarStationMachine.SLICES[0].length;
        for (Block fill : new Block[] { Blocks.GLASS, Blocks.WATER }) {
            for (int slice = -1; slice <= size; slice++) {
                for (int x = -1; x <= size; x++) {
                    boolean wall = slice < 0 || x < 0 || slice == size || x == size;
                    for (int y = 1; y < layers; y++) {
                        BlockPos pos = station.getBlockPos().relative(FRONT.getClockWise(), x - SonarStationMachine.COLUMN)
                                .above(y - SonarStationMachine.LAYER).relative(FRONT.getOpposite(), slice);
                        if (wall == (fill == Blocks.GLASS) && level.getBlockState(pos).isAir()) {
                            level.setBlockAndUpdate(pos, fill.defaultBlockState());
                        }
                    }
                }
            }
        }
    }

    private static UUID hub(GameTestHelper helper, SensorStationMachine station) {
        BlockPos hub = station.getBlockPos().above(16);
        UUID net = UUID.randomUUID();
        station.bindNet(net);
        helper.onEachTick(() -> ReconNet.registerNode(helper.getLevel(), hub, SourceIds.of(net), 128, 8, true, "hub"));
        return net;
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void theStationNeedsItsWholeShaft(GameTestHelper helper) {
        var whole = seismic(helper, 30, 7).station;
        var shallow = seismic(helper, 60, 6).station;
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(whole.isFormed(), "not formed");
            helper.assertFalse(shallow.isFormed(), "formed over a short shaft");
            helper.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 1200)
    public static void theStationWarmsUpThenHearsABlast(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var built = seismic(helper, 90, 7);
        SeismicStationMachine station = built.station;
        hub(helper, station);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(station.isFormed(), "not formed"))
                .thenExecuteAfter(5, () -> helper.assertValueEqual(station.getStatus(), SensorStationMachine.Status.NO_POWER, "unpowered"))
                .thenExecute(() -> built.power(level))
                .thenWaitUntil(() -> helper.assertValueEqual(station.getStatus(), SensorStationMachine.Status.STARTING, "powered"))
                .thenExecute(() -> {
                    helper.assertTrue(station.getDepth(0) < 0.1F, "probe down already");
                    built.warmUp(helper);
                })
                .thenIdle(60)
                .thenWaitUntil(() -> {
                    built.power(level);
                    // Blasts of the arenas around deafen the ground for NOISE_TICKS.
                    if (level.getGameTime() % (SeismicEvents.NOISE_TICKS + 20) == 0) {
                        BlockPos at = station.getBlockPos();
                        int x = at.getX() + 60;
                        SeismicEvents.report(level, x, level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, at.getZ()) - 6, at.getZ(), 16);
                    }
                    helper.assertTrue(station.getHeardAt() > 0, "heard nothing");
                })
                .thenSucceed();
    }

    private static Plot plot(ServerLevel level, SensorStationMachine station, Band band, double east) {
        BlockPos at = station.getBlockPos();
        return Plot.single(band, at.getX() + 0.5 + east, at.getY(), at.getZ() + 0.5, 1, 0, 1, 1, 9, ContactClass.VEHICLE, false, 0,
                level.getGameTime());
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void theRadarStationShowsRadarContactsInReachOnly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var built = radar(helper, 150);
        RadarStationMachine station = built.station;
        long net = SourceIds.of(hub(helper, station));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(station.isFormed(), "not formed"))
                .thenExecute(() -> built.power(level))
                .thenWaitUntil(() -> helper.assertValueEqual(station.getStatus(), SensorStationMachine.Status.STARTING, "powered"))
                .thenExecute(() -> built.warmUp(helper))
                .thenWaitUntil(() -> {
                    built.power(level);
                    if (level.getGameTime() % 10 == 0) {
                        ReconNet.contributePlots(level, net, List.of(plot(level, station, Band.RADAR, 300),
                                plot(level, station, Band.RADAR, 1400), plot(level, station, Band.RADAR, 1900),
                                plot(level, station, Band.THERMAL, -40)));
                    }
                    int[] contacts = station.getContacts();
                    helper.assertValueEqual(contacts.length, 2, "contacts");
                    helper.assertTrue(Math.abs(RadarStationMachine.distance(contacts[1]) - 1400) < 12, "wrong distance far out");
                    helper.assertTrue(Math.abs(RadarStationMachine.bearing(contacts[0]) - 90) < 10, "not in the east");
                    helper.assertTrue(Math.abs(RadarStationMachine.distance(contacts[0]) - 300) < 12, "wrong distance");
                })
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void theWatchtowerShowsHeatInReachOnly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var built = thermal(helper, 120);
        ThermalStationMachine station = built.station;
        long net = SourceIds.of(hub(helper, station));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(station.isFormed(), "not formed"))
                .thenExecute(() -> built.power(level))
                .thenWaitUntil(() -> helper.assertValueEqual(station.getStatus(), SensorStationMachine.Status.STARTING, "powered"))
                .thenExecute(() -> built.warmUp(helper))
                .thenWaitUntil(() -> {
                    built.power(level);
                    if (level.getGameTime() % 10 == 0) {
                        ReconNet.contributePlots(level, net, List.of(plot(level, station, Band.THERMAL, 40),
                                plot(level, station, Band.THERMAL, 700), plot(level, station, Band.RADAR, -40)));
                    }
                    int[] contacts = station.getContacts();
                    helper.assertValueEqual(contacts.length, 1, "contacts");
                    helper.assertTrue(Math.abs(ThermalStationMachine.bearing(contacts[0]) - 90) < 10, "not in the east");
                    helper.assertTrue(Math.abs(ThermalStationMachine.distance(contacts[0]) - 41) < 8, "wrong distance");
                })
                .thenIdle(40)
                .thenExecute(() -> helper.assertTrue(station.getContacts().length <= 1, "saw too much"))
                .thenWaitUntil(() -> helper.assertValueEqual(station.getContacts().length, 0, "kept a contact without power"))
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void theSonarNeedsWater(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var built = sonar(helper, 150);
        SonarStationMachine station = built.station;
        hub(helper, station);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(station.isFormed(), "not formed dry"))
                .thenExecute(() -> built.power(level))
                .thenWaitUntil(() -> helper.assertValueEqual(station.getStatus(), SensorStationMachine.Status.NO_WATER, "dry"))
                .thenExecute(() -> flood(level, station))
                .thenWaitUntil(() -> {
                    built.power(level);
                    helper.assertValueEqual(station.getStatus(), SensorStationMachine.Status.STARTING, "flooded");
                })
                .thenIdle(20)
                .thenExecute(() -> helper.assertTrue(station.isFormed(), "not formed in water"))
                .thenSucceed();
    }

    private static final int MEASURED = 5;

    @GameTest(template = ARENA, timeoutTicks = 600)
    public static void theSonarPingsOnRedstoneAndShowsWhatItHears(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var built = sonar(helper, 180);
        SonarStationMachine station = built.station;
        long net = SourceIds.of(hub(helper, station));
        flood(level, station);
        BlockPos beside = built.hatch.relative(FRONT);
        var energy = GTCapabilityHelper.getEnergyContainer(level, built.hatch, FRONT);
        long listening = GTValues.VA[GTValues.LV];
        long[] before = { 0 };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(station.isFormed(), "not formed"))
                .thenExecute(() -> built.power(level))
                .thenWaitUntil(() -> helper.assertValueEqual(station.getStatus(), SensorStationMachine.Status.STARTING, "powered"))
                .thenExecute(() -> built.warmUp(helper))
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertFalse(station.isPinging(), "pings without a signal");
                    built.power(level);
                    before[0] = energy.getEnergyStored();
                })
                .thenExecuteAfter(MEASURED, () -> {
                    helper.assertValueEqual(before[0] - energy.getEnergyStored(), listening * MEASURED, "draw while listening");
                    built.power(level);
                    level.setBlockAndUpdate(beside, Blocks.REDSTONE_BLOCK.defaultBlockState());
                })
                .thenWaitUntil(() -> helper.assertTrue(station.isPinging(), "does not ping"))
                .thenIdle(1)
                .thenExecute(() -> {
                    built.power(level);
                    before[0] = energy.getEnergyStored();
                })
                .thenExecuteAfter(MEASURED, () -> {
                    helper.assertValueEqual(before[0] - energy.getEnergyStored(), listening * 12 * MEASURED, "draw while pinging");
                    level.setBlockAndUpdate(beside, Blocks.GLASS.defaultBlockState());
                })
                .thenWaitUntil(() -> {
                    built.power(level);
                    helper.assertFalse(station.isPinging(), "pings on");
                })
                .thenWaitUntil(() -> {
                    built.power(level);
                    if (level.getGameTime() % 10 == 0) {
                        ReconNet.contributePlots(level, net, List.of(plot(level, station, Band.SONAR, 40),
                                plot(level, station, Band.RADAR, -40)));
                    }
                    int[] contacts = station.getContacts();
                    helper.assertValueEqual(contacts.length, 1, "contacts");
                    helper.assertTrue(Math.abs(SonarStationMachine.bearing(contacts[0]) - 90) < 10, "not in the east");
                    helper.assertTrue(Math.abs(SonarStationMachine.distance(contacts[0]) - 40) < 8, "wrong distance");
                })
                .thenSucceed();
    }
}
