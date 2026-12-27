package com.norwood.wfcore.common.machine;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.common.data.GTMachines;

import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.radar.DeepRumble;
import com.norwood.wfcore.radar.RadarFinds;
import com.mojang.authlib.GameProfile;
import com.norwood.wfcore.radar.RadarProfile;
import com.norwood.wfcore.radar.RadarSession;
import com.norwood.wfcore.radar.data.CalibratorData;
import com.norwood.wfcore.radar.data.RadarRegistryData;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class DeepScannerGameTest {

    private static final String ARENA = "powerline_arena_wide";
    private static final Direction FRONT = Direction.SOUTH;
    private record Built(RadarMachine scanner, BlockPos hatch) {

        void power(ServerLevel level) {
            var energy = GTCapabilityHelper.getEnergyContainer(level, hatch, FRONT);
            energy.changeEnergy(energy.getEnergyCapacity() - energy.getEnergyStored());
        }

        long stored(ServerLevel level) {
            return GTCapabilityHelper.getEnergyContainer(level, hatch, FRONT).getEnergyStored();
        }
    }

    private static BlockState facing(Block block) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, FRONT) :
                state.setValue(BlockStateProperties.HORIZONTAL_FACING, FRONT);
    }

    private static Block named(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
    }

    private static Built build(GameTestHelper helper, int height, int tier) {
        ServerLevel level = helper.getLevel();
        BlockPos controller = helper.absolutePos(new BlockPos(8, height, 10)), hatch = null;
        int inputs = 0;
        for (int slice = 0; slice < DeepScannerMachine.SLICES.length; slice++) {
            for (int y = 0; y < DeepScannerMachine.SLICES[slice].length; y++) {
                String row = DeepScannerMachine.SLICES[slice][y];
                for (int x = 0; x < row.length(); x++) {
                    BlockPos pos = controller.relative(FRONT.getClockWise(), x - DeepScannerMachine.COLUMN).above(y - DeepScannerMachine.LAYER)
                            .relative(FRONT.getOpposite(), slice);
                    BlockState state = switch (row.charAt(x)) {
                        case 'B' -> WFBlocks.CONCRETE_BASE.getDefaultState();
                        case 'C' -> named("wfcore:galvanized_steel_frame").defaultBlockState();
                        case 'D' -> WFBlocks.ALUMINIUM_SHEET_CASING.getDefaultState();
                        case 'E' -> WFBlocks.GALVANIZED_STEEL_CASING.getDefaultState();
                        case 'A' -> facing(WFMachines.SEISMIC_RADAR.getBlock());
                        case 'K' -> switch (inputs++) {
                            case 0 -> facing(GTMachines.ENERGY_INPUT_HATCH[tier].getBlock());
                            case 1 -> facing(GTMachines.AUTO_MAINTENANCE_HATCH.getBlock());
                            default -> WFBlocks.ALUMINIUM_SHEET_CASING.getDefaultState();
                        };
                        default -> null;
                    };
                    if (state != null) {
                        level.setBlockAndUpdate(pos, state);
                        if (state.is(GTMachines.ENERGY_INPUT_HATCH[tier].getBlock())) {
                            hatch = pos;
                        }
                    }
                }
            }
        }
        return new Built((RadarMachine) level.getBlockEntity(controller), hatch);
    }

    /** Four machines, enough for one cluster. */
    private static List<BlockPos> base(ServerLevel level, BlockPos corner) {
        List<BlockPos> machines = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            BlockPos pos = corner.offset((i & 1) * 4, 0, (i >> 1) * 4);
            RadarRegistryData.get(level).addMachine(pos, 5);
            machines.add(pos);
        }
        return machines;
    }

    private static void finishScan(GameTestHelper helper, Built built) {
        built.power(helper.getLevel());
        built.scanner.scanProgress = built.scanner.getScanDurationTicks() - 1;
        built.scanner.tickRadar();
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void theDeepScannerFindsOnlyWhatIsDeep(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Built built = build(helper, 40, GTValues.LV);
        RadarMachine scanner = built.scanner;
        UUID owner = UUID.randomUUID(), mate = UUID.randomUUID(), stranger = UUID.randomUUID();
        UUID faction = UUID.randomUUID();
        Function<UUID, UUID> factionOf = id -> id.equals(owner) || id.equals(mate) ? faction : null;

        BlockPos origin = scanner.getBlockPos();
        int deepY = level.getSeaLevel() - RadarProfile.SEISMIC.depthThreshold() - 8;
        BlockPos deep = new BlockPos(origin.getX() + 500, deepY, origin.getZ());
        List<BlockPos> machines = new ArrayList<>(base(level, deep));
        machines.addAll(base(level, new BlockPos(origin.getX() - 500, level.getSeaLevel() + 5, origin.getZ())));
        machines.addAll(base(level, new BlockPos(origin.getX(), level.getSeaLevel() + 120, origin.getZ() + 500)));
        List<RadarFinds.Area> first = new ArrayList<>();

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(scanner.isFormed(), "not formed"))
                .thenExecuteAfter(2, () -> {
                    built.power(level);
                    scanner.setOwnerUUID(owner);
                    helper.assertValueEqual(scanner.getRequiredCWUt(), 0, "computation");
                    helper.assertTrue(scanner.canScan(), "cannot scan bare");
                    scanner.startScan();
                })
                .thenExecuteAfter(20, () -> finishScan(helper, built))
                .thenExecute(() -> {
                    helper.assertFalse(scanner.isScanning(), "still scanning");
                    first.addAll(RadarFinds.get(level).of(level, origin));
                    helper.assertValueEqual(first.size(), 1, "bases found");
                    RadarFinds.Area area = first.get(0);
                    double off = Math.hypot(area.x() - (deep.getX() + 2), area.z() - (deep.getZ() + 2));
                    helper.assertTrue(off <= area.radius(), "base outside the area: " + off);
                    helper.assertTrue(off > 0, "area centred on the base");
                    helper.assertValueEqual(area.radius(), RadarFinds.ROUGH_RADIUS, "radius");
                    helper.assertTrue(area.rough() && area.value() == 0 && area.players() == 0, "leaks details");

                    long now = RadarFinds.now(level.getServer());
                    RadarFinds finds = RadarFinds.get(level);
                    helper.assertValueEqual(finds.visible(owner, factionOf, now).size(), 1, "owner");
                    helper.assertValueEqual(finds.visible(mate, factionOf, now).size(), 1, "faction member");
                    helper.assertTrue(finds.visible(stranger, factionOf, now).isEmpty(), "stranger sees it");
                    helper.assertTrue(finds.visible(owner, factionOf, now + RadarFinds.LIFETIME_TICKS).isEmpty(),
                            "never expires");

                    built.power(level);
                    scanner.startScan();
                })
                .thenExecuteAfter(20, () -> finishScan(helper, built))
                .thenExecute(() -> {
                    helper.assertValueEqual(RadarFinds.get(level).of(level, origin), first, "second scan");
                    machines.forEach(RadarRegistryData.get(level)::removeMachine);
                })
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void theDeepScanTakesAsLongOnAnyVoltage(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Built lv = build(helper, 50, GTValues.LV);
        Built hv = build(helper, 64, GTValues.HV);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(lv.scanner.isFormed() && hv.scanner.isFormed(), "not formed"))
                .thenExecuteAfter(2, () -> {
                    for (Built built : List.of(lv, hv)) {
                        helper.assertValueEqual(built.scanner.getScanDurationTicks(), 24_000, "duration");
                        built.power(level);
                        built.scanner.startScan();
                        built.power(level);
                        long before = built.stored(level);
                        built.scanner.tickRadar();
                        helper.assertValueEqual(before - built.stored(level), (long) GTValues.VA[GTValues.LV], "draw");
                        built.scanner.stopScan();
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = ARENA)
    public static void aMachineSetByADroneIsATarget(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(4, 3, 4));
        BlockState furnace = Blocks.FURNACE.defaultBlockState();
        level.setBlockAndUpdate(at, furnace);
        level.gameEvent(GameEvent.BLOCK_PLACE, at, GameEvent.Context.of(furnace));
        helper.assertTrue(RadarRegistryData.get(level).snapshot().containsKey(at.asLong()), "placed, not a target");
        level.destroyBlock(at, false);
        helper.assertFalse(RadarRegistryData.get(level).snapshot().containsKey(at.asLong()), "gone, still a target");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void theCalibratorFormsWithItsFaceOutside(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos controller = helper.absolutePos(new BlockPos(8, 0, 10)).atY(helper.getLevel().getSeaLevel() + 40);
        String[][] slices = { { "ASA", "F F", "F F", "AAA", "PPP" }, { "AAA", " C ", " C ", "ACA", "PPP" }, { "AAA", "F F", "F F", "AAA", "PPP" } };
        for (int slice = 0; slice < 3; slice++) {
            for (int y = 0; y < 5; y++) {
                for (int x = 0; x < 3; x++) {
                    BlockState state = switch (slices[slice][y].charAt(x)) {
                        case 'S' -> facing(WFMachines.SATELLITE_CALIBRATOR.getBlock());
                        case 'A' -> WFBlocks.ALUMINIUM_SHEET_CASING.getDefaultState();
                        case 'F' -> named("wfcore:galvanized_steel_frame").defaultBlockState();
                        case 'C' -> WFBlocks.CONDENSED_CABLES.getDefaultState();
                        case 'P' -> WFBlocks.BOLTABLE_CASING_BOLTED.getDefaultState();
                        default -> null;
                    };
                    if (state != null) {
                        level.setBlockAndUpdate(controller.relative(FRONT.getClockWise(), x - 1).above(y).relative(FRONT.getOpposite(), slice), state);
                    }
                }
            }
        }
        long[] target = { RadarSession.pack(controller.getX() + 20, controller.getZ()) };
        var profile = new GameProfile(UUID.randomUUID(), "surveyor");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(((CalibratorMachine) level.getBlockEntity(controller)).isFormed(), "not formed"))
                .thenExecute(() -> {
                    long now = level.getGameTime();
                    helper.assertValueEqual(RadarSession.placedMask(level, target, 128, 0), 0, "placed by nobody");
                    announce(level, controller, new FakePlayer(level, profile));
                    helper.assertValueEqual(RadarSession.placedMask(level, target, 128, 0), 0, "placed by a machine");
                    announce(level, controller, new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault()));
                    helper.assertValueEqual(RadarSession.placedMask(level, target, 128, now), 1, "placed by hand");
                    helper.assertValueEqual(RadarSession.placedMask(level, target, 128, now + 1), 0, "older than the session");
                    ((CalibratorMachine) level.getBlockEntity(controller)).onUnload();
                    helper.assertValueEqual(RadarSession.placedMask(level, target, 128, now), 1, "unloaded");
                    level.removeBlock(controller, false);
                    helper.assertValueEqual(RadarSession.placedMask(level, target, 128, now), 0, "broken");
                })
                .thenSucceed();
    }

    private static void announce(ServerLevel level, BlockPos at, ServerPlayer placer) {
        NeoForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(BlockSnapshot.create(level.dimension(), level, at),
                Blocks.STONE.defaultBlockState(), placer));
    }

    @GameTest(template = ARENA, timeoutTicks = 600)
    public static void theLargeRadarFormsAndNeedsItsCalibratorThroughout(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos controller = helper.absolutePos(new BlockPos(8, 200, 8));
        String[][] slices = LargeRadarStructure.SLICES;
        int hatches = 0;
        for (int slice = 0; slice < slices.length; slice++) {
            for (int y = 0; y < slices[slice].length; y++) {
                for (int x = 0; x < slices[slice][y].length(); x++) {
                    BlockState state = switch (slices[slice][y].charAt(x)) {
                        case 'A' -> facing(WFMachines.RADAR.getBlock());
                        case 'B' -> WFBlocks.CONCRETE_BASE.getDefaultState();
                        case 'C' -> named("wfcore:galvanized_steel_frame").defaultBlockState();
                        case 'D' -> WFBlocks.ALUMINIUM_SHEET_CASING.getDefaultState();
                        case 'E' -> WFBlocks.GALVANIZED_STEEL_CASING.getDefaultState();
                        case 'F' -> WFBlocks.CONDENSED_CABLES.getDefaultState();
                        case 'G' -> named("wfcore:galvanized_steel_block").defaultBlockState();
                        case 'H' -> WFBlocks.BOLTABLE_CASING_BOLTED.getDefaultState();
                        case 'I' -> named("gtceu:aluminium_frame").defaultBlockState();
                        case 'J' -> named("gtceu:aluminium_block").defaultBlockState();
                        case 'K' -> switch (hatches++) {
                            case 0 -> facing(GTMachines.ENERGY_INPUT_HATCH[GTValues.HV].getBlock());
                            case 1 -> facing(GTMachines.AUTO_MAINTENANCE_HATCH.getBlock());
                            default -> WFBlocks.ALUMINIUM_SHEET_CASING.getDefaultState();
                        };
                        default -> null;
                    };
                    if (state != null) {
                        level.setBlockAndUpdate(controller.relative(FRONT.getClockWise(), x - 8).above(y - 2).relative(FRONT.getOpposite(), slice - 3), state);
                    }
                }
            }
        }
        RadarMachine radar = (RadarMachine) level.getBlockEntity(controller);
        BlockPos calibrator = controller.offset(3000, 0, 0);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(radar.isFormed(), "not formed"))
                .thenExecute(() -> {
                    CalibratorData.get(level).add(calibrator, 1);
                    radar.sessionTargets = new long[] { RadarSession.pack(calibrator.getX(), calibrator.getZ()) };
                    radar.sessionTargetCount = 1;
                    radar.isActive = true;
                })
                .thenIdle(140)
                .thenExecute(() -> {
                    helper.assertTrue(radar.isActive, "stopped with its calibrator standing");
                    CalibratorData.get(level).remove(calibrator);
                })
                .thenIdle(60)
                .thenExecute(() -> helper.assertTrue(radar.isActive, "stopped at once"))
                .thenWaitUntil(() -> helper.assertFalse(radar.isActive, "went on without its calibrator"))
                .thenSucceed();
    }

    @GameTest(template = ARENA)
    public static void theRadarStillNeedsComputation(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(8, 70, 8));
        helper.getLevel().setBlockAndUpdate(pos, facing(WFMachines.RADAR.getBlock()));
        RadarMachine radar = (RadarMachine) helper.getLevel().getBlockEntity(pos);
        radar.voltageTier = radar.profile.minTier();
        helper.assertTrue(radar.getRequiredCWUt() > 0, "no computation required");
        helper.assertFalse(radar.hasComputation(), "computation from nowhere");
        helper.assertValueEqual(radar.getScanDurationTicks(), radar.profile.scanTicks(), "base duration");
        radar.voltageTier++;
        helper.assertTrue(radar.getScanDurationTicks() < radar.profile.scanTicks(), "no speed-up");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void theRumbleReachesOnlyDeepPlayersInRange(GameTestHelper helper) {
        RadarProfile profile = RadarProfile.SEISMIC;
        int sea = 63;
        int deep = sea - profile.depthThreshold() - 1;
        BlockPos scanner = new BlockPos(0, 70, 0);
        helper.assertTrue(DeepRumble.reaches(profile, scanner, new BlockPos(1000, deep, 0), sea), "deep");
        helper.assertFalse(DeepRumble.reaches(profile, scanner, new BlockPos(1000, deep + 1, 0), sea), "shallow");
        helper.assertFalse(DeepRumble.reaches(profile, scanner, new BlockPos(1100, deep, 0), sea), "out of range");
        helper.succeed();
    }
}
