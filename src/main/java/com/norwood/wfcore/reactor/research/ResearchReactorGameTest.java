package com.norwood.wfcore.reactor.research;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import com.mojang.authlib.GameProfile;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorFuelState;
import com.norwood.wfcore.reactor.ReactorTestRig;
import com.norwood.wfcore.reactor.RodControls;
import com.norwood.wfcore.reactor.ScramControls;
import com.wf.wflib.probe.api.ProbeActions;

import java.util.UUID;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class ResearchReactorGameTest {

    private static final String BATCH = "reactor_research";
    private static final BlockPos FOOT = new BlockPos(8, 3, 8);

    /** @param deep layers of water, 0 = dry */
    private static ResearchReactorMachine build(GameTestHelper helper, int deep) {
        for (int up = -1; up < 4; up++) {
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    boolean wall = up < 0 || Math.max(Math.abs(x), Math.abs(z)) == 2;
                    helper.setBlock(FOOT.offset(x, up, z), wall ? ResearchReactorContent.CASING.getDefaultState() :
                            up < deep ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
        BlockPos foot = helper.absolutePos(FOOT);
        helper.getLevel().setBlockAndUpdate(foot, ResearchReactorContent.RESEARCH_REACTOR.getBlock().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH).setValue(BlockStateProperties.WATERLOGGED, deep > 0));
        ResearchReactorMachine reactor = (ResearchReactorMachine) helper.getLevel().getBlockEntity(foot);
        for (int slot : new int[] { 0, 1, 2, 4, 5, 6 }) reactor.fuelSlots().setStackInSlot(slot, ResearchReactorContent.PLATE_U235.asStack());
        reactor.fuelSlots().setStackInSlot(9, ResearchReactorContent.PLATE_SOURCE.asStack());
        return reactor;
    }

    private static ItemStack target(double dose) {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(WFCore.id("isotope_target_cobalt")));
        if (dose > 0) new ReactorFuelState(dose, 0, 20, 20).write(stack);
        return stack;
    }

    private static boolean cobalt60(ItemStack stack) {
        return stack.is(BuiltInRegistries.ITEM.get(WFCore.id("isotope_cobalt_60")));
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void twoLayersOfWaterKeepItRunning(GameTestHelper helper) {
        ResearchReactorMachine reactor = build(helper, 2);
        reactor.targetSlots().setStackInSlot(0, target(0));
        reactor.setRodSetting(100);
        helper.startSequence().thenIdle(200).thenExecute(() -> {
            helper.assertTrue(reactor.flux() > 10, "flux " + reactor.flux());
            helper.assertTrue(reactor.temperature() < ResearchReactorContent.WARNING_TEMPERATURE.get() / 2, "temperature " + reactor.temperature());
            helper.assertTrue(ReactorFuelState.of(reactor.targetSlots().getStackInSlot(0)).burnup() > 0, "no dose");
            helper.assertTrue(helper.getLevel().getFluidState(reactor.getBlockPos().above()).isSource(), "no water round the shroud");
        }).thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 1200)
    public static void deeperWaterRunsCooler(GameTestHelper helper) {
        ResearchReactorMachine reactor = build(helper, 2);
        reactor.setRodSetting(100);
        double[] shallow = new double[1];
        helper.startSequence().thenIdle(500).thenExecute(() -> {
            shallow[0] = reactor.temperature();
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (x != 0 || z != 0) helper.setBlock(FOOT.offset(x, 2, z), Blocks.WATER);
        }).thenIdle(500).thenExecute(() -> helper.assertTrue(reactor.temperature() < shallow[0] - 5, shallow[0] + " -> " + reactor.temperature())).thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void aCapsuleLeftTooLongSpoils(GameTestHelper helper) {
        ResearchReactorMachine reactor = build(helper, 2);
        reactor.targetSlots().setStackInSlot(0, target(2));
        reactor.setRodSetting(100);
        helper.startSequence().thenIdle(60).thenExecute(() ->
                helper.assertTrue(reactor.targetSlots().getStackInSlot(0).is(ResearchReactorContent.WASTE.get()), "not spoiled")).thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void pipesTakeOnlyWhatIsFinished(GameTestHelper helper) {
        ResearchReactorMachine reactor = build(helper, 2);
        helper.startSequence().thenIdle(2).thenExecute(() -> {
            var pipe = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, reactor.getBlockPos(), Direction.DOWN);
            helper.assertTrue(pipe != null, "no item handler");
            helper.assertTrue(ItemHandlerHelper.insertItem(pipe, target(0), false).isEmpty(), "capsule refused");
            helper.assertTrue(ItemHandlerHelper.insertItem(pipe, new ItemStack(Blocks.DIRT), false).getCount() == 1, "dirt taken");
            int before = 0;
            for (int i = 0; i < pipe.getSlots(); i++) if (!pipe.extractItem(i, 1, true).isEmpty()) before++;
            helper.assertTrue(before == 0, before + " unfinished items offered");
            reactor.targetSlots().setStackInSlot(0, target(1));
            boolean got = false;
            for (int i = 0; i < pipe.getSlots(); i++) got |= cobalt60(pipe.extractItem(i, 1, false));
            helper.assertTrue(got && reactor.targetSlots().getStackInSlot(0).isEmpty(), "isotope not taken out");
        }).thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void theProbeMovesPlatesAndCapsules(GameTestHelper helper) {
        ResearchReactorMachine reactor = build(helper, 2);
        BlockPos foot = reactor.getBlockPos(), shroud = foot.above();
        helper.startSequence().thenIdle(2).thenExecute(() -> {
            ServerPlayer loads = visitor(reactor), unloads = visitor(reactor), collects = visitor(reactor);
            perform(shroud, ResearchReactorControls.PLATE, ResearchReactorControls.plateArg(reactor, false), loads);
            helper.assertTrue(count(loads, ResearchReactorContent.PLATE_MOX.asStack()) == 1, "plate not put in");
            perform(shroud, ResearchReactorControls.PLATE, ResearchReactorControls.plateArg(reactor, true), unloads);
            helper.assertTrue(count(unloads, ResearchReactorContent.PLATE_U235.asStack()) == 1, "plate not taken out");
            reactor.targetSlots().setStackInSlot(0, target(1));
            perform(foot, ResearchReactorControls.CAPSULE, ResearchReactorControls.capsuleArg(reactor, 0, true), collects);
            helper.assertTrue(collects.getInventory().hasAnyMatching(ResearchReactorGameTest::cobalt60), "no isotope");
            reactor.setRodSetting(100);
        }).thenIdle(40).thenExecute(() -> {
            ServerPlayer loads = visitor(reactor);
            perform(shroud, ResearchReactorControls.PLATE, ResearchReactorControls.plateArg(reactor, false), loads);
            helper.assertTrue(count(loads, ResearchReactorContent.PLATE_MOX.asStack()) == 2, "plate moved with the rods out");
            perform(reactor.scramBlock(), ScramControls.SCRAM, RodControls.arg(reactor, reactor.scramBlock()), visitor(reactor));
            helper.assertTrue(!reactor.isWorkingEnabled(), "SCRAM not pressed");
        }).thenIdle(60).thenExecute(() -> helper.assertTrue(reactor.flux() == 0, "flux " + reactor.flux())).thenSucceed();
    }

    /** One a press: wflib drops presses of the same player that follow too fast. */
    private static ServerPlayer visitor(ResearchReactorMachine reactor) {
        ServerPlayer player = new FakePlayer((ServerLevel) reactor.getLevel(), new GameProfile(UUID.randomUUID(), "plates"));
        player.setPos(reactor.getBlockPos().getX() + 0.5, reactor.getBlockPos().getY() + 0.1, reactor.getBlockPos().getZ() - 0.9);
        player.getInventory().add(ResearchReactorContent.PLATE_MOX.asStack(2));
        return player;
    }

    private static void perform(BlockPos pos, net.minecraft.resources.ResourceLocation action, int arg, ServerPlayer player) {
        ProbeActions.perform(pos, -1, action, arg, "", player);
    }

    private static int count(ServerPlayer player, ItemStack item) {
        return player.getInventory().countItem(item.getItem());
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void withoutWaterItMelts(GameTestHelper helper) {
        ResearchReactorMachine reactor = build(helper, 0);
        BlockPos foot = reactor.getBlockPos();
        reactor.setRodSetting(100);
        helper.startSequence().thenIdle(60).thenExecute(() -> {
            helper.assertTrue(reactor.temperature() > 60, "temperature " + reactor.temperature());
            reactor.setTemperature(ResearchReactorContent.MELTDOWN_TEMPERATURE.get() + 10);
        }).thenIdle(5).thenExecute(() -> helper.assertTrue(helper.getLevel().getBlockState(foot).is(ReactorContent.CORIUM.get()), "no corium")).thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void breakingItHotStillMeltsIt(GameTestHelper helper) {
        ResearchReactorMachine reactor = build(helper, 2);
        BlockPos foot = reactor.getBlockPos();
        helper.startSequence().thenIdle(2).thenExecute(() -> {
            reactor.setTemperature(ResearchReactorContent.MELTDOWN_TEMPERATURE.get() - 1);
            helper.getLevel().destroyBlock(foot.above(2), true);
        }).thenIdle(5).thenExecute(() -> helper.assertTrue(helper.getLevel().getBlockState(foot).is(ReactorContent.CORIUM.get()), "no corium")).thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void breakingAnyPartDropsOneReactorAndLeavesWater(GameTestHelper helper) {
        ResearchReactorMachine reactor = build(helper, 2);
        BlockPos foot = reactor.getBlockPos();
        helper.startSequence().thenIdle(2).thenExecute(() -> helper.getLevel().destroyBlock(foot.above(2), true)).thenIdle(5).thenExecute(() -> {
            helper.assertTrue(helper.getLevel().getBlockState(foot).is(Blocks.WATER) && helper.getLevel().getBlockState(foot.above()).is(Blocks.WATER), "parts or air left");
            helper.assertItemEntityCountIs(ResearchReactorContent.RESEARCH_REACTOR.asStack().getItem(), FOOT, 4, 1);
        }).thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void stateSurvivesSaveAndLoad(GameTestHelper helper) {
        ResearchReactorMachine reactor = build(helper, 2);
        helper.startSequence().thenIdle(2).thenExecute(() -> {
            reactor.setTemperature(500);
            var registries = helper.getLevel().registryAccess();
            var loaded = (ResearchReactorMachine) BlockEntity.loadStatic(reactor.getBlockPos(), reactor.getBlockState(), reactor.saveWithFullMetadata(registries), registries);
            helper.assertTrue(loaded.temperature() > 250, "temperature " + loaded.temperature());
            helper.assertTrue(loaded.fuelSlots().getStackInSlot(0).is(ResearchReactorContent.PLATE_U235.get()), "fuel lost");
        }).thenSucceed();
    }
}
