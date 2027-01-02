package com.norwood.wfcore.sensor;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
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
import com.norwood.wfcore.power.rtg.RtgContent;
import com.norwood.wfcore.power.rtg.RtgHatchMachine;
import com.norwood.wfcore.powerline.PowerLineGameTest;
import com.norwood.wfcore.powerline.PowerLines;
import com.norwood.wfcore.powerline.PylonBlockEntity;
import com.norwood.wfcore.powerline.PylonKind;
import it.unimi.dsi.fastutil.longs.LongSet;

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

    private record Built<T extends GridStationMachine>(T station, BlockPos hatch) {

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
    private static <T extends GridStationMachine> Built<T> build(GameTestHelper helper, String[][] slices, int column, int layer,
                                                                 Block controllerBlock, Block housing, int tier, int height, int pipes) {
        return build(helper, 10, slices, column, layer, controllerBlock, housing, tier, height, pipes);
    }

    @SuppressWarnings("unchecked")
    private static <T extends GridStationMachine> Built<T> build(GameTestHelper helper, int south, String[][] slices, int column, int layer,
                                                                   Block controllerBlock, Block housing, int tier, int height, int pipes) {
        ServerLevel level = helper.getLevel();
        BlockPos controller = helper.absolutePos(new BlockPos(8, height, south)), hatch = null;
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
                        case 'V' -> GTBlocks.CASING_LAMINATED_GLASS.getDefaultState();
                        case 'N' -> WFBlocks.BOLTABLE_CASING_BOLTED.getDefaultState();
                        case 'T' -> GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        case 'S' -> facing(controllerBlock);
                        case 'K' -> switch (inputs++) {
                            case 0 -> facing(GTMachines.ENERGY_INPUT_HATCH[tier].getBlock());
                            case 1 -> controllerBlock == WFMachines.RELAY_MAST.getBlock() ? housing.defaultBlockState() :
                                    facing(GTMachines.AUTO_MAINTENANCE_HATCH.getBlock());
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

    private static UUID hub(GameTestHelper helper, GridStationMachine station) {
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

    private static Built<RelayMastMachine> relay(GameTestHelper helper, int height) {
        return build(helper, RelayMastMachine.SLICES, RelayMastMachine.COLUMN, RelayMastMachine.LAYER,
                WFMachines.RELAY_MAST.getBlock(), WFBlocks.ALUMINIUM_SHEET_CASING.get(), GTValues.LV, height, 0);
    }

    private static Built<NetworkHubMachine> networkHub(GameTestHelper helper, int height) {
        return build(helper, NetworkHubMachine.SLICES, NetworkHubMachine.COLUMN, NetworkHubMachine.LAYER,
                WFMachines.NETWORK_HUB.getBlock(), WFBlocks.ALUMINIUM_SHEET_CASING.get(), GTValues.LV, height, 0);
    }

    @GameTest(template = ARENA, timeoutTicks = 600)
    public static void aRelayMastCarriesAFarNodeToTheHub(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var hub = networkHub(helper, 30);
        var mast = relay(helper, 80);
        UUID net = UUID.randomUUID();
        hub.station.bindNet(net);
        mast.station.bindNet(net);
        BlockPos far = mast.station.getBlockPos().above(125);
        helper.onEachTick(() -> {
            hub.power(level);
            mast.power(level);
            ReconNet.registerNode(level, far, SourceIds.of(net), 128, 0, false, "far");
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(hub.station.getStatus(), GridStationMachine.Status.ONLINE, "hub"))
                .thenWaitUntil(() -> helper.assertValueEqual(mast.station.getStatus(), GridStationMachine.Status.ONLINE, "mast"))
                .thenWaitUntil(() -> {
                    helper.assertValueEqual(ReconNet.grid(level, SourceIds.of(net)).hopsAt(far), 2, "links to the hub");
                    helper.assertValueEqual(mast.station.getCarried(), 1, "nodes behind the mast");
                    helper.assertValueEqual(hub.station.getLinks().length, 2 * NetworkStationMachine.STRIDE, "nodes on the hub's screen");
                })
                .thenExecute(() -> level.destroyBlock(mast.station.getBlockPos().above(10).relative(FRONT.getOpposite(), 2)
                        .relative(FRONT.getClockWise(), -1), false))
                .thenWaitUntil(() -> helper.assertValueEqual(ReconNet.grid(level, SourceIds.of(net)).hopsAt(far), -1, "links without the mast"))
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void moreReachTakesMorePower(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var built = relay(helper, 150);
        RelayMastMachine mast = built.station;
        hub(helper, mast);
        long[] before = new long[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(mast.isFormed(), "not formed"))
                .thenExecute(() -> {
                    helper.assertValueEqual(mast.getDraw(), 8L, "EU/t at 1500");
                    mast.tune(9000);
                    helper.assertValueEqual((int) mast.getRange(), 2500, "longest reach");
                    helper.assertValueEqual(mast.getDraw(), 32L, "EU/t at 2500");
                    mast.tune(0);
                    helper.assertValueEqual((int) mast.getRange(), 1500, "shortest reach");
                    mast.tune(2000);
                    helper.assertValueEqual(mast.getDraw(), 18L, "EU/t at 2000");
                    built.power(level);
                    before[0] = GTCapabilityHelper.getEnergyContainer(level, built.hatch, FRONT).getEnergyStored();
                })
                .thenIdle(10)
                .thenExecute(() -> helper.assertValueEqual(
                        before[0] - GTCapabilityHelper.getEnergyContainer(level, built.hatch, FRONT).getEnergyStored(), 180L, "EU over ten ticks"))
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void aRelayMastRunsOnAPellet(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var built = relay(helper, 200);
        level.setBlockAndUpdate(built.hatch, facing(RtgContent.MV_HATCH.getBlock()));
        hub(helper, built.station);
        ((RtgHatchMachine) level.getBlockEntity(built.hatch)).pellets.setStackInSlot(0, RtgContent.STRONTIUM_PELLET.asStack());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(built.station.getStatus(), GridStationMachine.Status.ONLINE, "on a pellet"))
                .thenIdle(100)
                .thenExecute(() -> helper.assertValueEqual(built.station.getStatus(), GridStationMachine.Status.ONLINE, "still on a pellet"))
                .thenSucceed();
    }

    private static PylonBlockEntity pylon(ServerLevel level, BlockPos pos) {
        BlockState state = PowerLines.PYLONS.get(PylonKind.PYLON_WOOD).get().defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        state.getBlock().setPlacedBy(level, pos, state, null, ItemStack.EMPTY);
        return (PylonBlockEntity) level.getBlockEntity(pos);
    }

    private static void source(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, GTMachines.CREATIVE_ENERGY.getBlock().defaultBlockState());
        CompoundTag tag = level.getBlockEntity(pos).saveWithoutMetadata(level.registryAccess());
        tag.putLong("voltage", 32);
        tag.putInt("amps", 2);
        tag.putInt("setTier", 1);
        tag.putBoolean("workingEnabled", true);
        tag.putBoolean("source", true);
        level.getBlockEntity(pos).loadWithComponents(tag, level.registryAccess());
    }

    /** Turns the hatch to the open. */
    private static Direction outward(ServerLevel level, BlockPos hatch) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (IntStream.range(1, 14).allMatch(i -> level.getBlockState(hatch.relative(side, i)).isAir())) {
                BlockState state = level.getBlockState(hatch);
                level.setBlockAndUpdate(hatch, state.setValue(state.hasProperty(BlockStateProperties.FACING) ? BlockStateProperties.FACING : BlockStateProperties.HORIZONTAL_FACING, side));
                return side;
            }
        }
        throw new IllegalStateException("walled in: " + hatch);
    }

    /** A builder near {@code pos}. */
    private static void visit(ServerLevel level, BlockPos pos, boolean there) {
        ChunkPos.rangeClosed(new ChunkPos(pos), 2).forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, there));
    }

    /** Nobody near: a mast fed over a line whose middle pylon is unloaded. */
    @GameTest(template = ARENA, timeoutTicks = 1600)
    public static void aFarStationRunsOverALineWithUnloadedPylons(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int south = 2400;
        BlockPos site = helper.absolutePos(new BlockPos(8, 30, south));
        visit(level, site, true);
        Built<NetworkHubMachine> hub = build(helper, south, NetworkHubMachine.SLICES, NetworkHubMachine.COLUMN, NetworkHubMachine.LAYER,
                WFMachines.NETWORK_HUB.getBlock(), WFBlocks.ALUMINIUM_SHEET_CASING.get(), GTValues.LV, 30, 0);
        Built<RelayMastMachine> mast = build(helper, south, RelayMastMachine.SLICES, RelayMastMachine.COLUMN, RelayMastMachine.LAYER,
                WFMachines.RELAY_MAST.getBlock(), WFBlocks.ALUMINIUM_SHEET_CASING.get(), GTValues.LV, 80, 0);
        UUID net = UUID.randomUUID();
        hub.station.bindNet(net);
        mast.station.bindNet(net);
        source(level, hub.hatch.relative(outward(level, hub.hatch)));
        Direction way = outward(level, mast.hatch);
        BlockPos start = mast.hatch.relative(way);
        visit(level, start.relative(way, 400), true);
        PylonBlockEntity near = pylon(level, start), middle = pylon(level, start.relative(way, 200)), far = pylon(level, start.relative(way, 400));
        PowerLineGameTest.link(near, middle, "manganese_phosphide_single_wire");
        PowerLineGameTest.link(middle, far, "manganese_phosphide_single_wire");
        source(level, far.getBlockPos().relative(way));
        BlockPos at = mast.station.getBlockPos(), sending = far.getBlockPos();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(mast.station.getStatus(), GridStationMachine.Status.ONLINE, "mast"))
                .thenWaitUntil(() -> helper.assertTrue(mast.station.isHolding() && hub.station.isHolding(), "not holding"))
                .thenExecute(() -> {
                    visit(level, site, false);
                    visit(level, start.relative(way, 400), false);
                })
                .thenIdle(600)
                .thenExecute(() -> {
                    helper.assertTrue(level.getChunkSource().getChunkNow(middle.getBlockPos().getX() >> 4, middle.getBlockPos().getZ() >> 4) == null, "middle pylon loaded");
                    helper.assertTrue(level.getBlockEntity(at) == mast.station && !mast.station.isRemoved(), "mast unloaded meanwhile");
                    helper.assertValueEqual(mast.station.getStatus(), GridStationMachine.Status.ONLINE, "mast on its own");
                    helper.assertTrue(mast.station.isHolding(), "probe line");
                    helper.assertTrue(StationChunks.get(level).chunksOf(at).contains(ChunkPos.asLong(sending)), "sending end not held");
                    level.destroyBlock(at, false);
                })
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertFalse(StationChunks.get(level).holds(at), "broken mast still holds");
                    helper.assertTrue(StationChunks.get(level).chunksOf(hub.station.getBlockPos()).contains(ChunkPos.asLong(sending)), "hub on the same line");
                    level.destroyBlock(hub.station.getBlockPos(), false);
                })
                .thenIdle(200)
                .thenExecute(() -> helper.assertTrue(
                        level.getChunkSource().getChunkNow(sending.getX() >> 4, sending.getZ() >> 4) == null, "sending end still loaded"))
                .thenSucceed();
    }

    @GameTest(template = ARENA)
    public static void heldChunksAreCappedAndSaved(GameTestHelper helper) {
        Map<Long, StationChunks.Hold> holds = new HashMap<>();
        for (long i = 0; i < 5; i++) {
            holds.put(i, new StationChunks.Hold(i == 4 ? 2 : 1, 10 - i, 50, new long[] { ChunkPos.asLong((int) i, 0) },
                    i == 3 ? Map.of(ChunkPos.asLong(40, 40), 50L) : Map.of()));
        }
        var wanted = StationChunks.wanted(holds, 2, 1);
        helper.assertValueEqual(wanted.keySet(), Set.of(2L, 3L, 4L), "the two oldest of a network");
        helper.assertValueEqual(wanted.get(3L).size(), 10, "own chunk and nine at the sending end");
        helper.assertFalse(StationChunks.lapsed(0, 12_000), "within the grace");
        helper.assertTrue(StationChunks.lapsed(0, 12_001), "past the grace");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void stationChunksSurviveARestart(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        StationChunks chunks = new StationChunks();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        chunks.keep(helper.getLevel(), pos, 7, LongSet.of(ChunkPos.asLong(pos)));
        CompoundTag saved = chunks.save(new CompoundTag(), registries);
        helper.assertValueEqual(StationChunks.load(saved, registries).save(new CompoundTag(), registries), saved, "saved chunks");
        helper.assertValueEqual(saved.getList("stations", 10).size(), 1, "stations");
        helper.succeed();
    }
}
