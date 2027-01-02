package com.norwood.wfcore.common.machine;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.common.data.WFMaterials;
import com.norwood.wfcore.common.data.WFMissiles;
import com.wf.combinedassault.rail.RailLevel;
import com.wf.combinedassault.rail.car.RailCar;
import com.wf.combinedassault.rail.gametest.TrainGameTest;
import com.wf.combinedassault.rail.map.Pose;
import com.wf.combinedassault.rail.map.RailMap;
import com.wf.wflib.missile.api.MissileData;
import com.wf.wflib.missile.api.MissileEntity;
import com.wf.wflib.missile.api.MissilePreset;
import com.wf.wflib.missile.api.WFLibAPI;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class MissileLauncherGameTest {

    /** The silo's front is north, the track behind it, {@link #TRACK} from its axis. */
    private static final BlockPos CONTROLLER = new BlockPos(30, 2, 0);
    private static final Direction FRONT = Direction.NORTH;
    private static final int TRACK = 7;
    private static final String HE = "wfcore:missile_he";

    private static BlockState facing(Block block, Direction front) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, front) :
                state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
    }

    private static MissileLauncherMachine build(ServerLevel level, BlockPos controller) {
        level.setBlockAndUpdate(controller, facing(WFMachines.MISSILE_LAUNCHER.getBlock(), FRONT));
        MissileLauncherMachine silo = (MissileLauncherMachine) level.getBlockEntity(controller);
        BlockPos pad = silo.launchPadPos();
        String[][] aisles = MissileLauncherStructure.AISLES;
        // Symmetric but for the controller: either way round along the aisles.
        for (int a = 0; a < aisles.length; a++) {
            for (int y = 0; y < aisles[a].length; y++) {
                for (int c = 0; c < aisles[a][y].length(); c++) {
                    BlockState state = switch (aisles[a][y].charAt(c)) {
                        case 'A' -> a == 0 && y == 0 && c == 3 ? facing(GTMachines.ENERGY_INPUT_HATCH[GTValues.EV].getBlock(), Direction.WEST) :
                                a == 0 && y == 0 && c == 4 ? facing(GTMachines.AUTO_MAINTENANCE_HATCH.getBlock(), Direction.WEST) :
                                        WFBlocks.REINFORCED_STAINLESS_CASING.getDefaultState();
                        case 'B' -> WFBlocks.CONCRETE_BASE.getDefaultState();
                        case 'C' -> ChemicalHelper.getBlock(TagPrefix.frameGt, WFMaterials.GalvanizedSteel).defaultBlockState();
                        case 'D' -> WFBlocks.GALVANIZED_STEEL_CASING.getDefaultState();
                        case 'E' -> WFBlocks.REINFORCED_STAINLESS_CASING.getDefaultState();
                        case 'F' -> GTBlocks.FIREBOX_STEEL.getDefaultState();
                        case 'G' -> ChemicalHelper.getBlock(TagPrefix.frameGt, GTMaterials.BlackSteel).defaultBlockState();
                        default -> null;
                    };
                    if (state != null) {
                        level.setBlockAndUpdate(pad.offset(a - 4, y, 0).relative(FRONT, c - 4), state);
                    }
                }
            }
        }
        return silo;
    }

    private static Vec3 track(MissileLauncherMachine silo, double along) {
        return Vec3.atBottomCenterOf(silo.launchPadPos()).add(along, 0, 0).add(Vec3.atLowerCornerOf(FRONT.getNormal()).scale(-TRACK));
    }

    private static int lay(GameTestHelper helper, MissileLauncherMachine silo) {
        Vec3 from = track(silo, -20), to = track(silo, 20);
        RailLevel rail = RailLevel.get(helper.getLevel());
        var refusal = rail.lay(RailMap.toPoint(new Pose(from.x, from.y, from.z, 0, 0), to.x, to.y, to.z).orElseThrow());
        helper.assertTrue(refusal == null, "not laid: " + refusal);
        return rail.map().nearest(from.x, from.y, from.z, 2).edge();
    }

    private static RailCar transporter(GameTestHelper helper, MissileLauncherMachine silo, int missiles) {
        return transporter(helper, silo, missiles, WFMissiles.HE.asStack());
    }

    private static RailCar transporter(GameTestHelper helper, MissileLauncherMachine silo, int missiles, ItemStack round) {
        RailCar car = TrainGameTest.car(helper, "rail_transporter", track(silo, 0).add(0, 0.5, 0), Direction.EAST.toYRot());
        for (int slot = 0; slot < car.getContainerSize() && missiles > 0; slot++) {
            if (car.canPlaceItem(slot, round)) {
                car.setItem(slot, round.copy());
                missiles--;
            }
        }
        helper.assertTrue(missiles == 0, "no room for " + missiles);
        return car;
    }

    private static int aboard(RailCar car) {
        int count = 0;
        for (int slot = 0; slot < car.getContainerSize(); slot++) {
            count += car.getItem(slot).isEmpty() ? 0 : 1;
        }
        return count;
    }

    /** A click on the controller, as the game does it. */
    static void click(GameTestHelper helper, BlockPos controller, Player player) {
        ServerLevel level = helper.getLevel();
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(controller), Direction.NORTH, controller, true);
        BlockState state = level.getBlockState(controller);
        ItemInteractionResult with = state.useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND, hit);
        if (with == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(level, player, hit);
        }
    }

    /** What no train carries goes in by hand, the rest does not. */
    @GameTest(template = "powerline_arena_wide", timeoutTicks = 400, skyAccess = true)
    public static void smallMissilesGoInByHand(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(CONTROLLER);
        MissileLauncherMachine silo = build(helper.getLevel(), at);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(silo.isFormed(), "not formed"))
                .thenExecute(() -> {
                    helper.assertFalse(silo.loadByHand(WFMissiles.HE.asStack()), "a train's missile by hand");
                    helper.assertTrue(silo.getSiloMissile().isEmpty() && silo.getAvailableMissiles().isEmpty(), "not empty");
                    player.setItemInHand(InteractionHand.MAIN_HAND, WFMissiles.ATGM.asStack(2));
                    click(helper, at, player);
                    helper.assertTrue(silo.getSiloMissile().is(WFMissiles.ATGM.get()) && silo.getSiloMissile().getCount() == 1, "not on the pad");
                    helper.assertTrue(player.getMainHandItem().getCount() == 1, "left in hand: " + player.getMainHandItem());
                    helper.assertTrue(silo.getSelectedMissileId().equals("wfcore:missile_atgm"), "selected: " + silo.getSelectedMissileId());
                    click(helper, at, player);
                    helper.assertTrue(player.getMainHandItem().getCount() == 1, "a second one on a taken pad");
                    helper.assertTrue(silo.extractSelected(false).is(WFMissiles.ATGM.get()) && silo.getSiloMissile().isEmpty(), "nothing to launch");
                    helper.assertTrue(silo.extractSelected(false).isEmpty(), "a missile out of nothing");
                })
                .thenSucceed();
    }

    private static MissileEntity interceptor(ServerLevel level, MissileLauncherMachine silo) {
        return level.getEntitiesOfClass(MissileEntity.class, new AABB(silo.launchPadPos()).inflate(200),
                m -> m.interceptor().isActive() && silo.controlId().equals(m.getControlId())).stream().findFirst().orElse(null);
    }

    /** One goes at a hostile missile by itself, one at the press of the button. Alone: others' missiles are hostile too. */
    @GameTest(template = "powerline_arena_wide", timeoutTicks = 2400, skyAccess = true, batch = "silo_interceptors")
    public static void siloLaunchesInterceptors(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RailLevel rail = RailLevel.get(level);
        MissileLauncherMachine silo = build(level, helper.absolutePos(CONTROLLER));
        Vec3 hold = Vec3.atBottomCenterOf(silo.launchPadPos()).add(30, 90, 0);
        RailCar[] car = new RailCar[1];
        int[] edge = new int[1];
        MissileEntity[] flying = new MissileEntity[2];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(silo.isFormed() && silo.energyContainer != null, "not formed"))
                .thenExecute(() -> {
                    edge[0] = lay(helper, silo);
                    car[0] = transporter(helper, silo, 2, WFMissiles.INTERCEPTOR.asStack());
                })
                .thenWaitUntil(() -> helper.assertTrue(silo.getSiloMissile().is(WFMissiles.INTERCEPTOR.get()) && silo.loadingTick() < 0,
                        "at " + silo.loadingTick() + ", waits for '" + silo.loadingWait() + "'"))
                .thenExecute(() -> {
                    helper.assertTrue(silo.computeLaunchState() == MissileLauncherMachine.LaunchState.NO_ENERGY, "without power: " + silo.computeLaunchState());
                    silo.energyContainer.addEnergy(MissileLauncherMachine.EU_PER_LAUNCH);
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertTrue(silo.computeLaunchState() == MissileLauncherMachine.LaunchState.READY, "wants a target: " + silo.computeLaunchState());
                    helper.assertTrue(interceptor(level, silo) == null && !silo.getSiloMissile().isEmpty(), "fired at nothing");
                    flying[0] = WFMissiles.HE.get().preset().build(level, hold.add(0, 200, 0));
                    flying[0].moveTo(hold.x, hold.y, hold.z, 0, 0);
                    level.addFreshEntity(flying[0]);
                })
                .thenWaitUntil(() -> {
                    flying[0].moveTo(hold.x, hold.y, hold.z, 0, 0);
                    flying[0].setDeltaMovement(Vec3.ZERO);
                    flying[1] = interceptor(level, silo);
                    helper.assertTrue(flying[1] != null, "no interceptor, " + silo.computeLaunchState());
                })
                .thenExecute(() -> {
                    helper.assertTrue(flying[0].getUUID().equals(flying[1].interceptor().lockTarget()), "goes at something else");
                    helper.assertTrue(silo.getSiloMissile().isEmpty(), "still on the pad");
                    helper.assertTrue(silo.energyContainer.getEnergyStored() < MissileLauncherMachine.EU_PER_LAUNCH, "for free");
                    silo.energyContainer.addEnergy(MissileLauncherMachine.EU_PER_LAUNCH);
                    flying[0].discard();
                    flying[1].discard();
                })
                .thenWaitUntil(() -> helper.assertTrue(silo.computeLaunchState() == MissileLauncherMachine.LaunchState.READY, "second: " + silo.computeLaunchState()))
                .thenExecute(() -> silo.requestLaunch(helper.makeMockPlayer(GameType.SURVIVAL)))
                .thenWaitUntil(() -> {
                    flying[1] = interceptor(level, silo);
                    helper.assertTrue(flying[1] != null, "not launched by hand, " + silo.computeLaunchState());
                })
                .thenExecute(() -> {
                    helper.assertTrue(flying[1].interceptor().lockTarget() == null, "locked on something gone");
                    helper.assertTrue(silo.getSiloMissile().isEmpty(), "pad not cleared");
                    flying[1].discard();
                    car[0].discard();
                })
                .thenWaitUntil(() -> helper.assertTrue(rail.trains().of(car[0].getUUID()) == null, "left behind"))
                .thenExecute(() -> helper.assertTrue(rail.remove(edge[0]), "track still held"))
                .thenSucceed();
    }

    /** Also the way to see the crane: {@code /test run crane_loads_the_silo}. */
    @GameTest(template = "powerline_arena_wide", timeoutTicks = 2000, skyAccess = true)
    public static void craneLoadsTheSilo(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RailLevel rail = RailLevel.get(level);
        MissileLauncherMachine silo = build(level, helper.absolutePos(CONTROLLER));
        RailCar[] car = new RailCar[1];
        int[] edge = new int[1];
        BlockPos[] litter = new BlockPos[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(silo.isFormed(), "not formed"))
                .thenExecute(() -> {
                    edge[0] = lay(helper, silo);
                    litter[0] = BlockPos.containing(track(silo, 0)).above(12);
                    // Over either cradle.
                    for (int x = -8; x <= 8; x++) {
                        level.setBlockAndUpdate(litter[0].east(x), Blocks.STONE.defaultBlockState());
                    }
                    car[0] = transporter(helper, silo, 2);
                })
                .thenWaitUntil(() -> helper.assertTrue(silo.loadingWait().equals("blocked"), "waits for '" + silo.loadingWait() + "'"))
                .thenExecute(() -> {
                    for (int x = -8; x <= 8; x++) {
                        level.removeBlock(litter[0].east(x), false);
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(silo.loadingTick() >= 50, "at " + silo.loadingTick() + ", waits for '" + silo.loadingWait() + "'"))
                .thenExecute(() -> {
                    helper.assertTrue(silo.getSiloMissile().isEmpty() && aboard(car[0]) == 2, "taken before the crane is there");
                    helper.assertTrue(silo.computeLaunchState() == MissileLauncherMachine.LaunchState.LOADING, "launches through the crane");
                    car[0].discard();
                })
                .thenWaitUntil(() -> helper.assertTrue(silo.loadingBack(), "goes on without a car"))
                .thenWaitUntil(() -> helper.assertTrue(silo.loadingTick() < 0, "at " + silo.loadingTick()))
                .thenWaitUntil(() -> helper.assertTrue(rail.trains().of(car[0].getUUID()) == null, "left behind"))
                .thenExecute(() -> {
                    helper.assertTrue(silo.getSiloMissile().isEmpty(), "a missile out of nothing");
                    car[0] = transporter(helper, silo, 2);
                })
                .thenWaitUntil(() -> helper.assertTrue(silo.loadingTick() >= SiloLift.TAKE + 5, "at " + silo.loadingTick() + ", waits for '" + silo.loadingWait() + "'"))
                .thenExecute(() -> helper.assertTrue(silo.getSiloMissile().is(WFMissiles.HE.get()) && aboard(car[0]) == 1, "not handed over"))
                .thenWaitUntil(() -> helper.assertTrue(silo.loadingTick() < 0, "at " + silo.loadingTick()))
                .thenExecute(() -> {
                    helper.assertTrue(silo.getAvailableMissiles().size() == 1 && silo.getSelectedMissileId().equals(HE), "offers " + silo.getAvailableMissiles());
                    helper.assertTrue(silo.computeLaunchState() != MissileLauncherMachine.LaunchState.LOADING, "still loading");
                })
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertTrue(aboard(car[0]) == 1 && silo.loadingTick() < 0, "loads onto a missile");
                    helper.assertTrue(silo.extractSelected(false).is(WFMissiles.HE.get()) && silo.getSiloMissile().isEmpty(), "nothing to launch");
                })
                .thenWaitUntil(() -> helper.assertTrue(aboard(car[0]) == 0 && silo.getSiloMissile().is(WFMissiles.HE.get()), "no second missile"))
                .thenExecute(() -> car[0].discard())
                .thenWaitUntil(() -> helper.assertTrue(rail.trains().of(car[0].getUUID()) == null, "left behind"))
                .thenExecute(() -> helper.assertTrue(rail.remove(edge[0]), "track still held"))
                .thenSucceed();
    }

    /** The circle on the silo's map against a real flight: an HE missile with a short tank, flown dry. */
    @GameTest(template = "powerline_arena_wide", timeoutTicks = 1200, skyAccess = true, batch = "missile_range")
    public static void missileRangeIsFlown(GameTestHelper helper) {
        int fuel = 700;
        ServerLevel level = helper.getLevel();
        MissilePreset preset = WFMissiles.HE.get().preset();
        Vec3 from = helper.absoluteVec(new Vec3(0, 40, 0));
        MissileEntity missile = preset.builder(level, from.add(0, 0, -20_000)).fuel(preset.fuelType(), fuel).build();
        missile.moveTo(from.x, from.y, from.z, 0, 0);
        level.addFreshEntity(missile);
        double want = MissileRange.of(fuel, preset.cruiseSpeed(), preset.altitudeParam(), from);
        double[] flown = new double[1];
        int[] left = {fuel};
        helper.startSequence()
                .thenWaitUntil(() -> {
                    MissileData data = WFLibAPI.getMissileData(level, missile.getUUID());
                    // Between the world and the simulation: neither has it for a moment.
                    if (data != null) {
                        left[0] = data.fuel();
                        flown[0] = Math.hypot(data.pos().x - from.x, data.pos().z - from.z);
                    }
                    helper.assertTrue(left[0] <= 1, left[0] + " fuel left at " + flown[0] + ", known: " + (data != null));
                })
                .thenExecute(() -> {
                    missile.discard();
                    WFCore.LOGGER.info("missile range: {} predicted, {} flown", want, flown[0]);
                    // The ground it covers on its way up is not counted.
                    helper.assertTrue(flown[0] >= want && flown[0] < want + preset.altitudeParam() - from.y, "flew " + flown[0] + ", predicted " + want);
                })
                .thenSucceed();
    }
}
