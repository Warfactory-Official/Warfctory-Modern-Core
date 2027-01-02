package com.norwood.wfcore.common.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.bombcore.BombConfig;
import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.common.data.WFMissiles;
import com.norwood.wfcore.common.data.WFRecipeTypes;
import com.norwood.wfcore.integration.combinedassault.rail.MissileBerths;
import com.norwood.wfcore.reactor.ReactorTestRig;
import com.wf.combinedassault.rail.RailLevel;
import com.wf.combinedassault.rail.car.RailCar;
import com.wf.combinedassault.rail.gametest.TrainGameTest;
import com.wf.combinedassault.rail.map.Pose;
import com.wf.combinedassault.rail.map.RailMap;
import com.wf.wflib.missile.api.MissileItem;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMaterials;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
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
        helper.assertTrue(a.takeByHand().isEmpty(), "a small nuke by hand");
        a.missileStore.storage.extractItem(0, 1, false);
        a.reportSmallNukes(0);
        helper.assertTrue(b.beforeWorking(nuke), "one carried off freed no place");
        helper.assertFalse(a.beforeWorking(nuke), "a nuke in production is not counted");
        b.onMachineDestroyed();
        helper.assertTrue(a.beforeWorking(nuke), "a lost factory kept its count");
        helper.succeed();
    }

    private static final int BUILD_TICKS = 1200;
    /** Columns of the apron. */
    private static final int POWER = 11, BUS = 10, MAINTENANCE = 9;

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

    private static final BlockPos CONTROLLER = new BlockPos(6, 2, 2);
    private static final String HE = "wfcore:missile_he";

    /** Track through the lane, both ends out of the hall. */
    private static int lay(GameTestHelper helper, MissileFactoryMachine factory) {
        Vec3 from = inLane(factory, -4), to = inLane(factory, MissileBuildingStructure.LENGTH + 4);
        RailLevel rail = RailLevel.get(helper.getLevel());
        var refusal = rail.lay(RailMap.toPoint(new Pose(from.x, from.y, from.z, Math.atan2(to.z - from.z, to.x - from.x), 0), to.x, to.y, to.z).orElseThrow());
        helper.assertTrue(refusal == null, "not laid: " + refusal);
        return rail.map().nearest(from.x, from.y, from.z, 2).edge();
    }

    private static Vec3 inLane(MissileFactoryMachine factory, double z) {
        Vec3 first = Vec3.atBottomCenterOf(factory.cell(0, 1, 4));
        return first.add(Vec3.atLowerCornerOf(factory.along().getNormal()).scale(z - 0.5));
    }

    private static RailCar transporter(GameTestHelper helper, MissileFactoryMachine factory, Direction nose) {
        return TrainGameTest.car(helper, "rail_transporter", inLane(factory, MissileBuildingStructure.LENGTH / 2.0).add(0, 0.5, 0), nose.toYRot());
    }

    /**
     * Also the way to see the animations: {@code /test run builds_missile_in_sight} makes four, one after the other; two go onto the
     * transporter, the third waits for another.
     */
    @GameTest(template = "powerline_arena_wide", timeoutTicks = BUILD_TICKS + 600)
    public static void buildsMissileInSight(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Direction front = Direction.WEST;
        MissileFactoryMachine factory = build(level, helper.absolutePos(CONTROLLER), front);
        power(level, factory.cell(0, 0, POWER).relative(front));
        GTCapabilityHelper.getItemHandler(level, factory.cell(0, 0, BUS), front).insertItem(0, new ItemStack(Items.IRON_INGOT, 64), false);
        lay(helper, factory);
        RailCar car = transporter(helper, factory, factory.along());
        int[] most = new int[1];
        boolean[] lay = new boolean[1];
        helper.onEachTick(() -> {
            int progress = factory.getRecipeLogic().getProgress();
            helper.assertTrue(Math.abs(progress - factory.getBuildProgress()) <= MissileFactoryMachine.PROGRESS_STEP || progress == 0,
                    "clients are at " + factory.getBuildProgress() + " of " + progress);
            most[0] = Math.max(most[0], factory.getBuildProgress());
            if (factory.storedCount() > 0) {
                lay[0] = true;
                helper.assertTrue(car.isEmpty(), "in two places");
                helper.assertFalse(factory.getRecipeLogic().isWorking(), "builds into the last missile");
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(factory.isFormed(), "not formed");
            helper.assertTrue(lay[0] && car.getItem(0).is(he()), factory.storedCount() + " missiles, waits for '" + factory.waitingFor() + "', " +
                    factory.getRecipeLogic().getStatus() + " at " + factory.getRecipeLogic().getProgress());
            helper.assertTrue(factory.storedCount() == 0, "still in the store");
            helper.assertTrue(most[0] >= BUILD_TICKS - MissileFactoryMachine.PROGRESS_STEP, "clients saw it up to " + most[0]);
            helper.assertTrue(factory.getRecipeLogic().isWorking(), "no second missile");
        });
    }

    private static Item he() {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(HE));
    }

    /** Waits as long as something is wrong, puts the missile back when the car goes, and loads the next. */
    @GameTest(template = "powerline_arena_wide", timeoutTicks = 1600)
    public static void missileWaitsForItsTransporter(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RailLevel rail = RailLevel.get(level);
        MissileFactoryMachine factory = build(level, helper.absolutePos(CONTROLLER), Direction.WEST);
        BlockPos litter = factory.cell(MissileBuildingStructure.LANE_TO - 1, 2, MissileBuildingStructure.LANE);
        RailCar[] car = new RailCar[1];
        int[] edge = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(factory.isFormed(), "not formed"))
                .thenExecute(() -> factory.missileStore.storage.insertItem(0, new ItemStack(he()), false))
                .thenWaitUntil(() -> helper.assertTrue(factory.waitingFor().equals("no_transporter"), factory.waitingFor()))
                .thenExecute(() -> {
                    helper.assertTrue(factory.onStands().equals(HE), "on the stands: " + factory.onStands());
                    edge[0] = lay(helper, factory);
                    car[0] = transporter(helper, factory, factory.along().getOpposite());
                })
                .thenWaitUntil(() -> helper.assertTrue(factory.waitingFor().equals("turned"), factory.waitingFor()))
                .thenExecute(() -> car[0].discard())
                .thenWaitUntil(() -> helper.assertTrue(rail.trains().of(car[0].getUUID()) == null, "left behind"))
                .thenExecute(() -> {
                    level.setBlockAndUpdate(litter, Blocks.STONE.defaultBlockState());
                    car[0] = transporter(helper, factory, factory.along());
                })
                .thenWaitUntil(() -> helper.assertTrue(factory.waitingFor().equals("blocked"), factory.waitingFor()))
                .thenExecute(() -> level.removeBlock(litter, false))
                .thenWaitUntil(() -> helper.assertTrue(factory.handOffTick() >= 100, "at " + factory.handOffTick()))
                .thenExecute(() -> {
                    helper.assertTrue(factory.takeByHand().isEmpty(), "taken off the crane");
                    car[0].discard();
                })
                .thenWaitUntil(() -> helper.assertTrue(factory.handOffBack(), "goes on without a car"))
                .thenWaitUntil(() -> helper.assertTrue(factory.handOffTick() < 0 && factory.waitingFor().equals("no_transporter"), "at " + factory.handOffTick()))
                .thenExecute(() -> {
                    helper.assertTrue(factory.storedCount() == 1, "lost");
                    car[0] = transporter(helper, factory, factory.along());
                })
                .thenWaitUntil(() -> helper.assertTrue(car[0].getItem(0).is(he()) && factory.storedCount() == 0, factory.waitingFor() + " at " + factory.handOffTick()))
                .thenWaitUntil(() -> helper.assertTrue(factory.handOffTick() < 0 && factory.onStands().isEmpty(), "crane not home"))
                .thenExecute(() -> car[0].discard())
                .thenWaitUntil(() -> helper.assertTrue(rail.trains().of(car[0].getUUID()) == null, "left behind"))
                .thenExecute(() -> helper.assertTrue(rail.remove(edge[0]), "track still held"))
                .thenSucceed();
    }

    /** What no train carries comes out into a sneaking empty hand, the rest stays. */
    @GameTest(template = "powerline_arena_wide", timeoutTicks = 400)
    public static void smallMissilesComeOutByHand(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(CONTROLLER);
        MissileFactoryMachine factory = build(helper.getLevel(), at, Direction.WEST);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setShiftKeyDown(true);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(factory.isFormed(), "not formed"))
                .thenExecute(() -> {
                    factory.missileStore.storage.insertItem(0, new ItemStack(he()), false);
                    factory.missileStore.storage.insertItem(1, WFMissiles.ATGM.asStack(3), false);
                    MissileLauncherGameTest.click(helper, at, player);
                    helper.assertTrue(player.getInventory().countItem(WFMissiles.ATGM.get()) == 3, "in hand: " + player.getMainHandItem());
                    helper.assertTrue(factory.storedCount() == 1, "left: " + factory.storedAll());
                    player.getInventory().clearContent();
                    MissileLauncherGameTest.click(helper, at, player);
                    helper.assertTrue(player.getInventory().isEmpty() && factory.storedCount() == 1, "a train's missile by hand");
                })
                .thenSucceed();
    }

    /** Every missile a transporter takes finds a cradle on an empty one; clear of the hall's crane there. */
    @GameTest(template = "powerline_arena_wide", timeoutTicks = 400)
    public static void everyMissileHasABerth(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RailLevel rail = RailLevel.get(level);
        MissileFactoryMachine factory = build(level, helper.absolutePos(CONTROLLER), Direction.WEST);
        RailCar[] car = new RailCar[1];
        int[] edge = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(factory.isFormed(), "not formed"))
                .thenExecute(() -> {
                    edge[0] = lay(helper, factory);
                    car[0] = transporter(helper, factory, factory.along());
                })
                .thenWaitUntil(() -> helper.assertTrue(car[0].isRailed(), "not on the track"))
                .thenIdle(20)
                .thenExecute(() -> {
                    List<String> none = new ArrayList<>();
                    int carried = 0;
                    for (Item item : BuiltInRegistries.ITEM) {
                        ItemStack round = new ItemStack(item);
                        if (!(item instanceof MissileItem) || !MissileBerths.carried(round)) {
                            continue;
                        }
                        carried++;
                        MissileBerths.Found found = MissileBerths.find(level, factory, round);
                        Vec3 at = found.berth() == null ? Vec3.ZERO : factory.inHall(found.berth().at());
                        if (found.berth() == null || Math.abs(at.x - MissileBuildingStructure.TRACK) > 0.1) {
                            none.add(item + " " + found.why() + " " + at);
                        }
                    }
                    helper.assertTrue(carried > 0 && none.isEmpty(), carried + " carried, no berth: " + none);
                    car[0].discard();
                })
                .thenWaitUntil(() -> helper.assertTrue(rail.trains().of(car[0].getUUID()) == null, "left behind"))
                .thenExecute(() -> helper.assertTrue(rail.remove(edge[0]), "track still held"))
                .thenSucceed();
    }
}
