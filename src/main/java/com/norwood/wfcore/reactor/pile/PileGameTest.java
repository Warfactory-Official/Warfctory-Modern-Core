package com.norwood.wfcore.reactor.pile;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import com.wf.wflib.probe.api.ProbeActions;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorFuelState;
import com.norwood.wfcore.reactor.ReactorTestRig;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class PileGameTest {

    private static final BlockPos BASE = new BlockPos(4, 3, 4);

    private static PileMachine build(GameTestHelper helper) {
        return build(helper, BASE, PileShape.STANDARD);
    }

    private static PileMachine build(GameTestHelper helper, BlockPos base, PileShape shape) {
        Map<Character, BlockState> palette = Map.of(
                'S', PileContent.CHICAGO_PILE.getBlock().defaultBlockState(),
                'B', PileContent.BRICK.getDefaultState(),
                'X', PileContent.BRICK.getDefaultState(),
                'G', PileContent.GRAPHITE.getDefaultState(),
                'F', PileContent.FUEL_PORT.getDefaultState(),
                'V', PileContent.VENT_PORT.getDefaultState(),
                'C', PileContent.CONTROL_PORT.getDefaultState(),
                'L', PileContent.LOADER.getDefaultState(),
                'W', PileContent.VENT.getDefaultState(),
                'R', PileContent.CONTROL_DRIVE.getDefaultState());
        return ReactorTestRig.build(helper, base, PileMachine.class, shape.slices(), palette, Map.of('B', List.of(
                GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock().defaultBlockState(),
                GTMachines.ITEM_EXPORT_BUS[GTValues.LV].getBlock().defaultBlockState(),
                GTMachines.FLUID_IMPORT_HATCH[GTValues.LV].getBlock().defaultBlockState(),
                GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState())));
    }

    /** A source and six natural uranium rods in every channel. */
    private static void load(PileMachine pile) {
        for (int slot = 0; slot < pile.shape().slots(); slot++) {
            pile.getRods().storage.setStackInSlot(slot, slot % pile.shape().deep == 0 ?
                    PileContent.NEUTRON_SOURCE.asStack() : PileContent.NATURAL_URANIUM.asStack());
        }
    }

    private static double burnup(PileMachine pile) {
        return ReactorFuelState.of(pile.getRods().storage.getStackInSlot(1)).burnup();
    }

    private static void air(GameTestHelper helper, PileMachine pile) {
        String[][] slices = pile.shape().slices();
        for (int back = 0; back < slices.length; back++) {
            for (int up = 0; up < slices[back].length; up++) {
                for (int side = 0; side < slices[back][up].length(); side++) {
                    if (slices[back][up].charAt(side) != 'B') continue;
                    IFluidHandler tank = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,
                            pile.cell(side, up, back), pile.getFrontFacing());
                    if (tank != null) {
                        tank.fill(new FluidStack(GTMaterials.Air.getFluid(), 16_000), IFluidHandler.FluidAction.EXECUTE);
                        return;
                    }
                }
            }
        }
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_pile", timeoutTicks = 100)
    public static void thePileForms(GameTestHelper helper) {
        PileMachine pile = build(helper);
        helper.succeedWhen(() -> helper.assertTrue(pile.isFormed(), "not formed"));
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_pile", timeoutTicks = 200)
    public static void uraniumWearsAndScramStopsIt(GameTestHelper helper) {
        PileMachine pile = build(helper);
        double[] at = new double[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(pile.isFormed(), "not formed"))
                .thenExecute(() -> {
                    load(pile);
                    air(helper, pile);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(burnup(pile) > 0, "uranium did not wear");
                    helper.assertTrue(!pile.isBurning(), "burns with air");
                    helper.assertValueEqual(ReactorTestRig.hear(helper, pile.getBlockPos(), () -> pile.setWorkingEnabled(false)),
                            List.of("scram"), "sounds of a scram");
                })
                .thenIdle(20)
                .thenExecute(() -> at[0] = burnup(pile))
                .thenIdle(20)
                .thenExecute(() -> helper.assertTrue(burnup(pile) - at[0] < 0.001, "still reacting after scram"))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_pile", timeoutTicks = 100)
    public static void rodsSurviveSaveAndLoad(GameTestHelper helper) {
        PileMachine pile = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(pile.isFormed(), "not formed"))
                .thenExecute(() -> load(pile))
                .thenIdle(25)
                .thenExecute(() -> {
                    var registries = helper.getLevel().registryAccess();
                    CompoundTag saved = pile.saveWithFullMetadata(registries);
                    int heat = pile.getChannelHeat(0);
                    double worn = burnup(pile);
                    pile.getRods().storage.setStackInSlot(1, ItemStack.EMPTY);
                    pile.loadWithComponents(saved, registries);
                    helper.assertTrue(burnup(pile) == worn && worn > 0, "wear lost");
                    helper.assertTrue(pile.getChannelHeat(0) == heat, "heat lost");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_pile", timeoutTicks = 200)
    public static void theDeskShowsAndPushesRods(GameTestHelper helper) {
        PileMachine pile = build(helper);
        int source = BuiltInRegistries.ITEM.getId(PileContent.NEUTRON_SOURCE.get()), uranium = BuiltInRegistries.ITEM.getId(PileContent.NATURAL_URANIUM.get());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(pile.isFormed(), "not formed"))
                .thenExecute(() -> {
                    load(pile);
                    air(helper, pile);
                    pile.moveRods(30);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertValueEqual(pile.slotItem(0), source, "front rod");
                    helper.assertValueEqual(pile.slotItem(pile.shape().deep - 1), uranium, "back rod");
                    helper.assertValueEqual(pile.readout(PileMachine.TARGET), 70, "rods out");
                    helper.assertTrue(pile.readout(PileMachine.FLUX) > 0 && pile.readout(PileMachine.AIR) > 0, "no flux or air");
                    helper.assertTrue(pile.push(0), "no push");
                    helper.assertValueEqual(pile.slotItem(1), source, "rod behind the front");
                    pile.hitScram();
                    helper.assertTrue(!pile.isWorkingEnabled(), "SCRAM did nothing");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_pile", timeoutTicks = 3000)
    public static void scramAndAirPutTheFireOut(GameTestHelper helper) {
        PileMachine pile = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(pile.isFormed(), "not formed"))
                .thenExecute(() -> load(pile))
                .thenIdle(300)
                .thenExecute(() -> helper.assertTrue(!pile.isBurning(), "no time to react"))
                .thenWaitUntil(() -> helper.assertTrue(pile.isBurning(), "no fire"))
                .thenIdle(100)
                .thenExecute(() -> {
                    pile.hitScram();
                    air(helper, pile);
                })
                .thenWaitUntil(() -> helper.assertTrue(!pile.isBurning(), "still burns"))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_pile_fire", timeoutTicks = 2000)
    public static void withoutAirItBurnsDownToCorium(GameTestHelper helper) {
        PileMachine pile = build(helper);
        BlockPos[] core = new BlockPos[1];
        double burnTicks = PileContent.TUNING.settings().get("fire_ticks_to_collapse");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(pile.isFormed(), "not formed"))
                .thenExecute(() -> {
                    core[0] = pile.cell(2, 1, 4);
                    PileContent.TUNING.set("fire_ticks_to_collapse", 100);
                    load(pile);
                    for (int slot = 1; slot < pile.shape().slots(); slot += pile.shape().deep) {
                        pile.getRods().storage.setStackInSlot(slot, PileContent.WASTE.asStack());
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(pile.isBurning(), "no fire"))
                .thenWaitUntil(() -> helper.assertTrue(
                        helper.getLevel().getBlockState(core[0]).is(ReactorContent.CORIUM.get()), "no corium"))
                .thenExecute(() -> PileContent.TUNING.set("fire_ticks_to_collapse", burnTicks))
                .thenSucceed();
    }

    private static void runs(GameTestHelper helper, PileShape shape) {
        PileMachine pile = build(helper, new BlockPos(2, 2, 2), shape);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(pile.isFormed(), "not formed"))
                .thenExecute(() -> {
                    helper.assertTrue(pile.shape().equals(shape), "found another pile");
                    load(pile);
                    air(helper, pile);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(burnup(pile) > 0, "uranium did not wear");
                    var registries = helper.getLevel().registryAccess();
                    var loaded = (PileMachine) BlockEntity.loadStatic(pile.getBlockPos(), pile.getBlockState(), pile.saveWithFullMetadata(registries), registries);
                    helper.assertValueEqual(loaded.getRods().getSlots(), shape.slots(), "slots after loading");
                    helper.assertTrue(loaded.getRods().getStackInSlot(shape.slots() - 1).is(PileContent.NATURAL_URANIUM.get()), "last rod lost");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_pile", timeoutTicks = 200)
    public static void theSmallestRuns(GameTestHelper helper) {
        runs(helper, PileShape.example(5, 5, 5));
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_pile", timeoutTicks = 200)
    public static void aLopsidedOneRuns(GameTestHelper helper) {
        runs(helper, PileShape.example(12, 5, 8));
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_pile_large", timeoutTicks = 200)
    public static void theLargestRuns(GameTestHelper helper) {
        runs(helper, PileShape.example(15, 15, 15));
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_pile", timeoutTicks = 300)
    public static void anotherChannelKeepsTheRodsOfTheOthers(GameTestHelper helper) {
        PileMachine pile = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(pile.isFormed(), "not formed"))
                .thenExecute(() -> {
                    load(pile);
                    // x = 4 is a plane of control rods
                    set(helper, pile, 4, 1, 0, PileContent.FUEL_PORT);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(!pile.isFormed(), "channels cross");
                    set(helper, pile, 4, 1, 0, PileContent.BRICK);
                    set(helper, pile, 5, 1, 0, PileContent.BRICK);
                    set(helper, pile, 5, 1, 6, PileContent.BRICK);
                })
                .thenWaitUntil(() -> helper.assertTrue(pile.isFormed() && pile.shape().channels() == 8, "channel not taken out"))
                .thenExecute(() -> {
                    for (int c = 0; c < 8; c++) {
                        helper.assertTrue(pile.getRods().getStackInSlot(c * 7).is(PileContent.NEUTRON_SOURCE.get()) &&
                                pile.getRods().getStackInSlot(c * 7 + 6).is(PileContent.NATURAL_URANIUM.get()), "rods of channel " + c);
                    }
                    var loose = helper.getLevel().getEntitiesOfClass(ItemEntity.class, pile.structureBounds().inflate(2), item -> item.getItem().getItem() instanceof PileRodItem);
                    helper.assertValueEqual(loose.stream().mapToInt(item -> item.getItem().getCount()).sum(), 7, "rods fallen out");
                    loose.forEach(ItemEntity::discard);
                })
                .thenSucceed();
    }

    private static void set(GameTestHelper helper, PileMachine pile, int x, int y, int z, BlockEntry<?> block) {
        helper.getLevel().setBlockAndUpdate(pile.at(x, y, z), block.getDefaultState());
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_pile", timeoutTicks = 200)
    public static void rodsComeOutAtTheLoader(GameTestHelper helper) {
        PileMachine pile = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(pile.isFormed(), "not formed"))
                .thenExecute(() -> {
                    load(pile);
                    probe(helper, pile, 0, false);
                    helper.assertTrue(pile.getRods().getStackInSlot(0).isEmpty() && pile.getRods().getStackInSlot(1).is(PileContent.NEUTRON_SOURCE.get()), "not pushed");
                    // six rods wait, the bus has room for four stacks of one
                    probe(helper, pile, 0, true);
                    int left = 0;
                    for (int i = 0; i < 7; i++) if (!pile.getRods().getStackInSlot(i).isEmpty()) left++;
                    helper.assertTrue(left < 6, "not emptied");
                    helper.assertTrue(!pile.getRods().getStackInSlot(7).isEmpty(), "emptied its neighbour");
                })
                .thenSucceed();
    }

    /** One player a press: wflib drops presses that follow too fast. */
    private static void probe(GameTestHelper helper, PileMachine pile, int channel, boolean empty) {
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "loader"));
        BlockPos loader = pile.loaderCell(channel);
        player.setPos(loader.relative(pile.getFrontFacing(), 2).getBottomCenter());
        ProbeActions.perform(loader, -1, PileControls.LOADER, PileControls.arg(pile, channel, empty), "", player);
    }
}
