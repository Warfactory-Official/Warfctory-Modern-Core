package com.norwood.wfcore.reactor.crane;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.reactor.ReactorTestRig;
import com.norwood.wfcore.reactor.RodHost;
import com.norwood.wfcore.reactor.rbmk.RbmkContent;
import com.norwood.wfcore.reactor.rbmk.RbmkGameTest;
import com.norwood.wfcore.reactor.rbmk.RbmkMachine;
import com.norwood.wfcore.reactor.rbmk.RbmkShape;
import com.norwood.wfcore.reactor.rbmk.RbmkSim;
import com.norwood.wfcore.reactor.zirnox.ZirnoxContent;
import com.norwood.wfcore.reactor.zirnox.ZirnoxMachine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class CraneGameTest {

    private static final String BATCH = "rod_crane";
    private static final BlockPos REACTOR = new BlockPos(10, 3, 6), STATION = new BlockPos(12, 3, 20);
    private static final int WEST = 7, EAST = 23, NORTH = 3, SOUTH = 30, TOP = 7;

    private record Rig(CraneMachine crane, RbmkMachine reactor) {

        String state() {
            return crane.state();
        }

        CompoundTag page() {
            CompoundTag page = new CompoundTag();
            crane.writeScreen(page);
            return page;
        }

        /** The map is as the operator sees it, half a turn from the reactor's own order. */
        int slot(int cell) {
            int grid = reactor.rodGrid(), at = grid * grid - 1 - cell;
            return at / grid * RbmkSim.WIDTH + at % grid;
        }

        ItemStack rod(int cell) {
            return reactor.rodIn(slot(cell));
        }
    }

    private static void runways(GameTestHelper helper, int south) {
        runways(helper, south, TOP);
    }

    private static void runways(GameTestHelper helper, int south, int top) {
        BlockState rail = CraneContent.RUNWAY.getDefaultState().setValue(RunwayBlock.AXIS, Direction.Axis.Z);
        for (int x : new int[] { WEST, EAST }) {
            for (int z = NORTH; z <= south; z++) helper.setBlock(x, top, z, rail);
            helper.setBlock(x, top - 1, NORTH, Blocks.STONE);
            helper.setBlock(x, top - 1, south, Blocks.STONE);
        }
    }

    /** The station stands past the arena's edge, so the arena's barrier wall crosses the crane's way. */
    private static void clearBarriers(GameTestHelper helper, int top) {
        for (BlockPos pos : BlockPos.betweenClosed(WEST - 1, 3, NORTH, EAST + 1, top + 8, SOUTH)) {
            if (helper.getBlockState(pos).is(Blocks.BARRIER)) helper.setBlock(pos, Blocks.AIR);
        }
    }

    private static Rig build(GameTestHelper helper, boolean runways) {
        String plain = "PPPPPPPPP", fuel = "PFPFPFPFP";
        RbmkMachine reactor = RbmkGameTest.build(helper, REACTOR, RbmkShape.of(plain, fuel, plain, fuel, plain, fuel, plain, fuel, plain));
        clearBarriers(helper, TOP);
        if (runways) runways(helper, SOUTH);
        return new Rig(station(helper), reactor);
    }

    private static CraneMachine station(GameTestHelper helper) {
        BlockState casing = GTBlocks.CASING_STEEL_SOLID.getDefaultState();
        return ReactorTestRig.build(helper, STATION, CraneMachine.class, CraneMachine.SLICES, Map.of(
                'S', CraneContent.CRANE.getBlock().defaultBlockState(), 'K', CraneContent.CONSOLE.getDefaultState(),
                'C', casing, 'X', casing), Map.of('C', List.of(
                        GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock().defaultBlockState(),
                        GTMachines.ITEM_EXPORT_BUS[GTValues.ULV].getBlock().defaultBlockState(),
                        GTMachines.ENERGY_INPUT_HATCH[GTValues.MV].getBlock().defaultBlockState(),
                        GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState())));
    }

    private static void power(GameTestHelper helper, Rig rig) {
        power(helper, rig.crane);
    }

    private static void power(GameTestHelper helper, CraneMachine crane) {
        helper.onEachTick(() -> {
            var energy = GTCapabilityHelper.getEnergyContainer(helper.getLevel(), crane.cell(2, 0, 1), Direction.NORTH);
            if (energy != null) energy.changeEnergy(energy.getEnergyCapacity() - energy.getEnergyStored());
        });
    }

    private static void ready(GameTestHelper helper, Rig rig) {
        helper.assertTrue(rig.crane.isFormed() && rig.reactor.isFormed(), "not formed");
        helper.assertTrue(rig.state().equals("idle") && rig.page().contains("reactor"), "state " + rig.state());
    }

    private static int fuelled(Rig rig) {
        byte[] rods = rig.page().getByteArray("rods");
        for (int cell = 0; cell < rods.length; cell++) {
            if (rods[cell] == RodHost.NO_ROD) return cell;
        }
        return -1;
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void craneNeedsRunways(GameTestHelper helper) {
        Rig rig = build(helper, false);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(rig.crane.isFormed(), "not formed"))
                .thenIdle(5)
                .thenExecute(() -> helper.assertTrue(rig.state().equals("no_runway"), rig.state()))
                .thenExecute(() -> runways(helper, NORTH + 3))
                .thenIdle(45)
                .thenExecute(() -> helper.assertTrue(rig.crane.gantry() == null, "ran on runways that end before it"))
                .thenExecute(() -> runways(helper, SOUTH))
                .thenIdle(45)
                .thenExecute(() -> ready(helper, rig))
                .thenExecute(() -> helper.setBlock(EAST, TOP, 15, Blocks.AIR))
                .thenIdle(45)
                .thenExecute(() -> helper.assertTrue(rig.crane.gantry() == null || rig.crane.gantry().from() > helper.absolutePos(new BlockPos(0, 0, 15)).getZ(),
                        "bridges the gap"))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 1600)
    public static void craneLoadsAndSwaps(GameTestHelper helper) {
        Rig rig = build(helper, true);
        power(helper, rig);
        int[] cell = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, rig))
                .thenExecute(() -> {
                    rig.crane.store().setStackInSlot(0, RbmkContent.LEU.asStack());
                    rig.crane.store().setStackInSlot(1, RbmkContent.LEU.asStack());
                    cell[0] = fuelled(rig);
                    rig.crane.pressScreen(CranePage.LOAD);
                    rig.crane.pressScreen(CranePage.ROD + cell[0]);
                })
                .thenWaitUntil(() -> helper.assertTrue(rig.rod(cell[0]).is(RbmkContent.LEU.get()), "not loaded: " + rig.state()))
                .thenExecute(() -> helper.assertTrue(rig.crane.held().isEmpty(), "rod is in two places"))
                .thenIdle(25)
                .thenExecute(() -> rig.reactor.seatRod(rig.slot(cell[0]), RbmkContent.SPENT.asStack()))
                .thenWaitUntil(() -> helper.assertTrue(rig.rod(cell[0]).is(RbmkContent.LEU.get()), "not swapped: " + rig.state()))
                .thenExecute(() -> {
                    int spent = 0, left = 0;
                    for (int slot = 0; slot < 2 * CraneMachine.SIDE; slot++) {
                        ItemStack rod = rig.crane.store().getStackInSlot(slot);
                        if (rod.is(RbmkContent.SPENT.get())) spent++;
                        if (rod.is(RbmkContent.LEU.get())) left++;
                    }
                    var bus = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, rig.crane.cell(1, 0, 1), Direction.NORTH);
                    if (bus.getStackInSlot(0).is(RbmkContent.SPENT.get())) spent++;
                    helper.assertTrue(spent == 1 && left == 0, "spent " + spent + ", fresh left " + left);
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 900)
    public static void craneStopsWhenFull(GameTestHelper helper) {
        Rig rig = build(helper, true);
        int[] cell = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, rig))
                .thenExecute(() -> {
                    cell[0] = fuelled(rig);
                    var bus = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, rig.crane.cell(1, 0, 1), Direction.NORTH);
                    for (int slot = 0; slot < bus.getSlots(); slot++) {
                        ((IItemHandlerModifiable) bus).setStackInSlot(slot, new ItemStack(Blocks.DIRT, 64));
                    }
                    for (int slot = CraneMachine.SIDE; slot < 2 * CraneMachine.SIDE; slot++) rig.crane.store().setStackInSlot(slot, RbmkContent.SPENT.asStack());
                    rig.reactor.seatRod(rig.slot(cell[0]), RbmkContent.SPENT.asStack());
                })
                .thenWaitUntil(() -> helper.assertTrue(rig.state().equals("spent_full"), rig.state()))
                .thenExecute(() -> rig.crane.store().setStackInSlot(CraneMachine.SIDE, ItemStack.EMPTY))
                .thenWaitUntil(() -> helper.assertTrue(rig.state().equals("no_power"), "ran without power: " + rig.state()))
                .thenExecute(() -> power(helper, rig))
                .thenWaitUntil(() -> helper.assertTrue(rig.rod(cell[0]).isEmpty() && rig.crane.held().isEmpty(), "still there: " + rig.state()))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 900)
    public static void craneByHand(GameTestHelper helper) {
        Rig rig = build(helper, true);
        power(helper, rig);
        double[] from = new double[1];
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, rig))
                .thenExecute(() -> {
                    from[0] = rig.crane.grabAt().x;
                    rig.crane.pressScreen(CranePage.LEFT);
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    double way = (rig.crane.grabAt().x - from[0]) * rig.crane.viewerRight().getOpposite().getStepX();
                    helper.assertTrue(way > 0.3 && way < 1, "moved " + way);
                    helper.assertTrue(rig.state().equals("by_hand"), rig.state());
                    rig.crane.store().setStackInSlot(0, RbmkContent.LEU.asStack());
                    rig.crane.pressScreen(CranePage.LOAD);
                    rig.crane.pressScreen(CranePage.ROD + fuelled(rig));
                })
                .thenIdle(30)
                .thenExecute(() -> helper.assertTrue(rig.state().equals("by_hand"), "takes over too early"))
                .thenWaitUntil(() -> helper.assertTrue(!rig.crane.held().isEmpty(), "does not go back to work: " + rig.state()))
                .thenSucceed();
    }

    private static int load(Rig rig) {
        rig.crane.store().setStackInSlot(0, RbmkContent.LEU.asStack());
        int cell = fuelled(rig);
        rig.crane.pressScreen(CranePage.LOAD);
        rig.crane.pressScreen(CranePage.ROD + cell);
        return cell;
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 900)
    public static void craneStopsAboveABlockAndResumes(GameTestHelper helper) {
        Rig rig = build(helper, true);
        power(helper, rig);
        int[] cell = new int[1];
        BlockPos[] above = new BlockPos[1];
        double[] height = new double[1];
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, rig))
                .thenExecute(() -> {
                    cell[0] = load(rig);
                    for (RodHost.Channel channel : rig.reactor.rodChannels()) {
                        if (channel.slot() == rig.slot(cell[0])) above[0] = BlockPos.containing(channel.top());
                    }
                    helper.getLevel().setBlockAndUpdate(above[0], Blocks.STONE.defaultBlockState());
                })
                .thenWaitUntil(() -> helper.assertTrue(rig.state().equals("blocked"), rig.state()))
                .thenExecute(() -> height[0] = rig.crane.grabAt().y)
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(rig.state().equals("blocked"), rig.state());
                    helper.assertTrue(rig.crane.held().is(RbmkContent.LEU.get()) && rig.rod(cell[0]).isEmpty(), "rod moved");
                    double grab = rig.crane.grabAt().y;
                    helper.assertTrue(grab == height[0] && grab - 3 >= above[0].getY() + 1 - 0.01, "rod in the block: " + grab);
                    helper.getLevel().setBlockAndUpdate(above[0], Blocks.AIR.defaultBlockState());
                })
                .thenWaitUntil(() -> helper.assertTrue(rig.rod(cell[0]).is(RbmkContent.LEU.get()), "not loaded: " + rig.state()))
                .thenExecute(() -> helper.assertTrue(rig.reactor.rodsOpen(rig.slot(cell[0])), "through the lid"))
                .thenWaitUntil(() -> helper.assertTrue(!rig.reactor.lidOpening(rig.slot(cell[0])), "lid left open"))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 600)
    public static void craneByHandStopsAtABlock(GameTestHelper helper) {
        Rig rig = build(helper, true);
        power(helper, rig);
        double[] from = new double[1];
        BlockPos[] wall = new BlockPos[1];
        Runnable push = () -> {
            if (helper.getLevel().getGameTime() % 4 == 0) rig.crane.pressScreen(CranePage.LEFT);
        };
        boolean[] pushing = new boolean[1];
        helper.onEachTick(() -> {
            if (pushing[0]) push.run();
        });
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, rig))
                .thenExecute(() -> {
                    Vec3 grab = rig.crane.grabAt();
                    from[0] = grab.x;
                    int left = rig.crane.viewerRight().getOpposite().getStepX();
                    wall[0] = BlockPos.containing(grab.x + 3 * left, rig.crane.gantry().y() + 4, grab.z);
                    helper.getLevel().setBlockAndUpdate(wall[0], Blocks.STONE.defaultBlockState());
                    pushing[0] = true;
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    double way = Math.abs(rig.crane.grabAt().x - from[0]);
                    helper.assertTrue(rig.state().equals("blocked"), rig.state());
                    helper.assertTrue(way > 0.1 && way < 2, "moved " + way);
                    helper.getLevel().setBlockAndUpdate(wall[0], Blocks.AIR.defaultBlockState());
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    double way = Math.abs(rig.crane.grabAt().x - from[0]);
                    helper.assertTrue(way > 3 && rig.state().equals("by_hand"), rig.state() + " after " + way);
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "rod_crane_cooling", timeoutTicks = 900)
    public static void craneHoldsSpentRodsUntilCool(GameTestHelper helper) {
        Rig rig = build(helper, true);
        power(helper, rig);
        CraneContent.TUNING.set("cooling_seconds", 5);
        int[] cell = new int[1];
        long[] placed = new long[1];
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, rig))
                .thenExecute(() -> {
                    cell[0] = fuelled(rig);
                    rig.reactor.seatRod(rig.slot(cell[0]), RbmkContent.SPENT.asStack());
                })
                .thenWaitUntil(() -> helper.assertTrue(rig.crane.store().getStackInSlot(CraneMachine.SIDE).is(RbmkContent.SPENT.get()),
                        "not in the container: " + rig.state()))
                .thenExecute(() -> {
                    placed[0] = helper.getLevel().getGameTime();
                    helper.assertTrue(rig.page().getInt("hot") == 1 && rig.page().getInt("cool") == 5, "page " + rig.page());
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    var registries = helper.getLevel().registryAccess();
                    CraneMachine copy = (CraneMachine) BlockEntity.loadStatic(rig.crane.getBlockPos(), rig.crane.getBlockState(),
                            rig.crane.saveWithFullMetadata(registries), registries);
                    int left = rig.crane.cooling(CraneMachine.SIDE);
                    helper.assertTrue(left > 0 && left < 100 && copy.cooling(CraneMachine.SIDE) == left, "cooling lost: " + left);
                    helper.assertTrue(copy.store().getStackInSlot(CraneMachine.SIDE).is(RbmkContent.SPENT.get()), "rod lost");
                    helper.assertTrue(bus(helper, rig).getStackInSlot(0).isEmpty(), "left hot");
                })
                .thenWaitUntil(() -> helper.assertTrue(bus(helper, rig).getStackInSlot(0).is(RbmkContent.SPENT.get()), "still in"))
                .thenExecute(() -> {
                    long took = helper.getLevel().getGameTime() - placed[0];
                    CraneContent.TUNING.set("cooling_seconds", 120);
                    helper.assertTrue(took >= 90 && took <= 120, "cooled " + took);
                    helper.assertTrue(rig.crane.store().getStackInSlot(CraneMachine.SIDE).isEmpty(), "rod is in two places");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "rod_crane_zirnox", timeoutTicks = 1600)
    public static void craneWorksThroughTheZirnoxRoof(GameTestHelper helper) {
        int top = 20;
        BlockState casing = BuiltInRegistries.BLOCK.get(WFCore.id("zirnox_casing")).defaultBlockState();
        ZirnoxMachine reactor = ReactorTestRig.build(helper, new BlockPos(6, 2, 2), ZirnoxMachine.class, ZirnoxMachine.SLICES,
                Map.of('S', ZirnoxContent.ZIRNOX.getBlock().defaultBlockState(), 'C', casing, 'F', casing, 'X', casing,
                        'H', BuiltInRegistries.BLOCK.get(WFCore.id("zirnox_graphite")).defaultBlockState(), 'W', WFBlocks.CONCRETE_BASE.getDefaultState(),
                        'G', GTBlocks.CASING_GRATE.getDefaultState(), 'P', GTBlocks.CASING_STEEL_PIPE.getDefaultState(),
                        'B', ChemicalHelper.getBlock(TagPrefix.frameGt, GTMaterials.Steel).defaultBlockState()),
                Map.of('C', List.of(casing, casing,
                        GTMachines.FLUID_IMPORT_HATCH[GTValues.HV].getBlock().defaultBlockState(),
                        GTMachines.FLUID_IMPORT_HATCH[GTValues.HV].getBlock().defaultBlockState(),
                        GTMachines.FLUID_EXPORT_HATCH[GTValues.HV].getBlock().defaultBlockState(),
                        GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState())));
        clearBarriers(helper, top);
        runways(helper, SOUTH, top);
        CraneMachine crane = station(helper);
        power(helper, crane);
        var rod = BuiltInRegistries.ITEM.get(WFCore.id("zirnox_rod_uranium"));
        CompoundTag page = new CompoundTag();
        helper.startSequence()
                .thenWaitUntil(() -> {
                    crane.writeScreen(page);
                    helper.assertTrue(reactor.isFormed() && page.contains("reactor"), "state " + crane.state());
                })
                .thenExecute(() -> {
                    crane.store().setStackInSlot(0, new ItemStack(rod));
                    crane.pressScreen(CranePage.LOAD);
                    byte[] rods = page.getByteArray("rods");
                    for (int cell = 0; cell < rods.length; cell++) {
                        if (rods[cell] == RodHost.NO_ROD) {
                            crane.pressScreen(CranePage.ROD + cell);
                            return;
                        }
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(reactor.rodChannels().stream().anyMatch(c -> reactor.rodIn(c.slot()).is(rod)),
                        "not loaded: " + crane.state()))
                .thenExecute(() -> helper.assertTrue(helper.getLevel().getBlockState(reactor.cell(6, 14, 6)).isAir(), "cover shut on the crane"))
                .thenWaitUntil(() -> helper.assertTrue(helper.getLevel().getBlockState(reactor.cell(6, 14, 6)).is(Blocks.BARRIER), "cover left open"))
                .thenSucceed();
    }

    private static IItemHandlerModifiable bus(GameTestHelper helper, Rig rig) {
        return (IItemHandlerModifiable) helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, rig.crane.cell(1, 0, 1),
                Direction.NORTH);
    }

    /** The reactor's controller chunk belongs to another region; what goes to the server thread waits here. */
    private static final class Foreign implements CraneRegions {

        private final ChunkPos chunk;
        private final List<Runnable> surveys = new ArrayList<>();
        private final Set<BlockPos> leased = new HashSet<>();
        private Runnable exchange;

        private Foreign(BlockPos reactor) {
            chunk = new ChunkPos(reactor);
        }

        @Override
        public boolean mayTouch(ServerLevel level, BlockPos pos) {
            return !new ChunkPos(pos).equals(chunk);
        }

        @Override
        public void onServerThread(String what, Runnable op) {
            if (what.endsWith("exchange")) exchange = op;
            else surveys.add(op);
        }

        @Override
        public void lease(ServerLevel level, BlockPos pos) {
            leased.add(pos);
        }

        private void answer() {
            Runnable op = exchange;
            exchange = null;
            op.run();
        }
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "rod_crane_regions", timeoutTicks = 3000)
    public static void craneAsksTheServerThreadForAForeignReactor(GameTestHelper helper) {
        Rig rig = build(helper, true);
        power(helper, rig);
        Foreign[] other = new Foreign[1];
        CraneRegions real = CraneMachine.regions;
        int[] cell = new int[1];
        helper.onEachTick(() -> {
            if (other[0] == null) return;
            List<Runnable> due = List.copyOf(other[0].surveys);
            other[0].surveys.clear();
            due.forEach(Runnable::run);
        });
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, rig))
                .thenExecute(() -> CraneMachine.regions = other[0] = new Foreign(rig.reactor.getBlockPos()))
                .thenIdle(5)
                .thenExecute(() -> cell[0] = load(rig))
                .thenWaitUntil(() -> helper.assertTrue(other[0].exchange != null, "did not ask: " + rig.state()))
                .thenIdle(30)
                .thenExecute(() -> {
                    helper.assertTrue(rig.crane.held().is(RbmkContent.LEU.get()) && rig.rod(cell[0]).isEmpty(), "moved unanswered");
                    var registries = helper.getLevel().registryAccess();
                    CraneMachine copy = (CraneMachine) BlockEntity.loadStatic(rig.crane.getBlockPos(), rig.crane.getBlockState(),
                            rig.crane.saveWithFullMetadata(registries), registries);
                    helper.assertTrue(copy.held().is(RbmkContent.LEU.get()), "lost by saving");
                    rig.reactor.seatRod(rig.slot(cell[0]), RbmkContent.MOX.asStack());
                    other[0].answer();
                    helper.assertTrue(rig.crane.held().is(RbmkContent.LEU.get()) && rig.rod(cell[0]).is(RbmkContent.MOX.get()),
                            "seated into a filled channel");
                    helper.assertTrue(other[0].leased.contains(rig.crane.getBlockPos()) &&
                            other[0].leased.contains(rig.reactor.getBlockPos()), "leased " + other[0].leased);
                })
                .thenWaitUntil(() -> helper.assertTrue(rig.crane.held().isEmpty(), "not stashed: " + rig.state()))
                .thenExecute(() -> {
                    rig.crane.pressScreen(CranePage.UNLOAD);
                    rig.crane.pressScreen(CranePage.ROD + cell[0]);
                })
                .thenWaitUntil(() -> helper.assertTrue(other[0].exchange != null, "did not ask to unload: " + rig.state()))
                .thenExecute(() -> {
                    rig.reactor.pullRod(rig.slot(cell[0]));
                    other[0].answer();
                    helper.assertTrue(rig.crane.held().isEmpty(), "took a rod that was gone");
                    rig.reactor.seatRod(rig.slot(cell[0]), RbmkContent.MOX.asStack());
                })
                .thenIdle(45)
                .thenExecute(() -> {
                    rig.crane.pressScreen(CranePage.UNLOAD);
                    rig.crane.pressScreen(CranePage.ROD + cell[0]);
                })
                .thenWaitUntil(() -> helper.assertTrue(other[0].exchange != null, "did not ask again: " + rig.state()))
                .thenExecute(() -> {
                    other[0].answer();
                    helper.assertTrue(rig.crane.held().is(RbmkContent.MOX.get()) && rig.rod(cell[0]).isEmpty(), "not handed over");
                })
                .thenWaitUntil(() -> helper.assertTrue(rig.crane.held().isEmpty(), "not put down: " + rig.state()))
                .thenIdle(45)
                .thenExecute(() -> {
                    rig.crane.pressScreen(CranePage.LOAD);
                    rig.crane.pressScreen(CranePage.ROD + cell[0]);
                })
                .thenWaitUntil(() -> helper.assertTrue(other[0].exchange != null, "did not ask to load: " + rig.state()))
                .thenExecute(() -> {
                    helper.getLevel().removeBlock(rig.reactor.getBlockPos(), false);
                    other[0].answer();
                    helper.assertTrue(!rig.crane.held().isEmpty(), "rod went into a broken reactor");
                    CraneMachine.regions = real;
                })
                .thenSucceed();
    }
}
