package com.norwood.wfcore.power.steam_main;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorTestRig;
import com.norwood.wfcore.reactor.SteamGrade;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class SteamMainGameTest {

    private static final String BATCH = "power_steam_main";

    private static void pipe(GameTestHelper helper, int x, int z) {
        BlockPos rel = new BlockPos(x, 2, z);
        helper.setBlock(rel, SteamMainContent.PIPE.get());
        SteamMainBlockEntity pipe = (SteamMainBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(rel));
        pipe.setConnection(Direction.WEST, true, false);
        pipe.setConnection(Direction.EAST, true, false);
    }

    private static FluidHatchPartMachine hatch(GameTestHelper helper, int x, int z, boolean export, Direction facing) {
        BlockPos rel = new BlockPos(x, 2, z);
        var definition = export ? GTMachines.FLUID_EXPORT_HATCH[GTValues.LuV] :
                GTMachines.FLUID_IMPORT_HATCH[GTValues.LuV];
        helper.setBlock(rel, definition.getBlock().defaultBlockState());
        var hatch = (FluidHatchPartMachine) helper.getLevel().getBlockEntity(helper.absolutePos(rel));
        hatch.setFrontFacing(facing);
        return hatch;
    }

    private static FluidHatchPartMachine[] line(GameTestHelper helper, int z, int length) {
        FluidHatchPartMachine source = hatch(helper, 1, z, true, Direction.EAST);
        FluidHatchPartMachine sink = hatch(helper, 2 + length, z, false, Direction.WEST);
        for (int x = 2; x < 2 + length; x++) pipe(helper, x, z);
        return new FluidHatchPartMachine[] { source, sink };
    }

    private static int amount(FluidHatchPartMachine hatch) {
        return hatch.tank.getStorages()[0].getFluidAmount();
    }

    private static void add(FluidHatchPartMachine hatch, FluidStack stack) {
        var tank = hatch.tank.getStorages()[0];
        FluidStack held = tank.getFluid();
        tank.setFluid(held.isEmpty() ? stack : held.copyWithAmount(held.getAmount() + stack.getAmount()));
        hatch.tank.onContentsChanged();
    }

    private static void empty(FluidHatchPartMachine hatch) {
        hatch.tank.getStorages()[0].setFluid(FluidStack.EMPTY);
        hatch.tank.onContentsChanged();
    }

    private static IFluidHandler face(GameTestHelper helper, int x, int z) {
        return helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,
                helper.absolutePos(new BlockPos(x, 2, z)), Direction.WEST);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void steamMainCarriesFullReactorFlowOver32Blocks(GameTestHelper helper) {
        flow(helper, 4, SteamGrade.SUPERCRITICAL, 2_200);
        flow(helper, 8, SteamGrade.HIGH_PRESSURE, 12_000);
        helper.runAfterDelay(110, helper::succeed);
    }

    private static void flow(GameTestHelper helper, int z, SteamGrade grade, int rate) {
        FluidHatchPartMachine[] ends = line(helper, z, 33);
        long[] supplied = { 0 }, received = { 0 };
        int[] tick = { 0 };
        helper.onEachTick(() -> {
            int now = tick[0]++;
            if (now < 5 || now > 105) return;
            received[0] += amount(ends[1]);
            empty(ends[1]);
            if (now < 105) {
                helper.assertTrue(amount(ends[0]) <= rate, grade + " backs up: " + amount(ends[0]));
                add(ends[0], grade.stack(rate));
                supplied[0] += rate;
            } else {
                helper.assertTrue(supplied[0] == received[0] + amount(ends[0]),
                        grade + " supplied " + supplied[0] + " received " + received[0] + " left " + amount(ends[0]));
                helper.assertTrue(received[0] >= supplied[0] - rate, grade + " late: " + received[0]);
            }
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void steamMainRefusesOrdinarySteam(GameTestHelper helper) {
        FluidHatchPartMachine[] ends = line(helper, 4, 3);
        add(ends[0], GTMaterials.Steam.getFluid(4_000));
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(amount(ends[0]) == 4_000 && amount(ends[1]) == 0, "moved steam");
            IFluidHandler main = face(helper, 3, 4);
            FluidStack steam = GTMaterials.Steam.getFluid(100);
            helper.assertTrue(main.fill(steam, FluidAction.EXECUTE) == 0 && !main.isFluidValid(0, steam),
                    "took ordinary steam");
            int took = main.fill(SteamGrade.SUPERHEATED.stack(100), FluidAction.EXECUTE);
            helper.assertTrue(took == 100 && amount(ends[1]) == 100, "took " + took + ", sink " + amount(ends[1]));
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void steamMainSplitAndRejoinKeepsEveryMillibucket(GameTestHelper helper) {
        FluidHatchPartMachine[] ends = line(helper, 4, 9);
        long[] supplied = { 0 };
        int[] tick = { 0 }, atSplit = { 0 };
        helper.onEachTick(() -> {
            int now = tick[0]++;
            if (now >= 5 && now < 65) {
                add(ends[0], SteamGrade.HIGH_PRESSURE.stack(100));
                supplied[0] += 100;
            }
            if (now == 25) {
                helper.assertTrue(amount(ends[1]) > 0, "nothing before the split");
                helper.setBlock(new BlockPos(6, 2, 4), Blocks.AIR);
                atSplit[0] = amount(ends[1]);
            }
            if (now == 45) {
                helper.assertTrue(amount(ends[1]) == atSplit[0], "crossed a gap");
                pipe(helper, 6, 4);
            }
            if (now == 80) {
                helper.assertTrue(amount(ends[1]) > atSplit[0], "did not rejoin");
                helper.assertTrue(amount(ends[0]) + amount(ends[1]) == supplied[0],
                        amount(ends[0]) + " + " + amount(ends[1]) + " != " + supplied[0]);
                helper.succeed();
            }
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void steamMainSurvivesSaveAndLoad(GameTestHelper helper) {
        line(helper, 4, 33);
        helper.assertTrue(helper.getLevel().getRecipeManager().byKey(WFCore.id("assembler/steam_main")).isPresent(),
                "no recipe");
        helper.runAfterDelay(3, () -> {
            var level = helper.getLevel();
            var registries = level.registryAccess();
            BlockPos first = helper.absolutePos(new BlockPos(2, 2, 4));
            BlockPos last = helper.absolutePos(new BlockPos(34, 2, 4));
            LevelSteamNet saved = LevelSteamNet.getOrCreate(level);
            LevelSteamNet loaded = new LevelSteamNet(level, saved.save(new CompoundTag(), registries), registries);
            SteamNet net = loaded.getNetFromPos(first);
            helper.assertTrue(net != null && net.containsNode(last), "net not restored whole");
            helper.assertTrue(net.getAllNodes().get(first).openConnections ==
                    saved.getNetFromPos(first).getAllNodes().get(first).openConnections, "connections");
            SteamMainBlockEntity pipe = (SteamMainBlockEntity) level.getBlockEntity(first);
            var copy = (SteamMainBlockEntity) BlockEntity.loadStatic(first, pipe.getBlockState(),
                    pipe.saveWithFullMetadata(registries), registries);
            helper.assertTrue(copy.isConnected(Direction.WEST) && copy.isConnected(Direction.EAST), "faces lost");
            helper.succeed();
        });
    }

    private static final String REGION_BATCH = "power_steam_main_regions";

    /** A region worker owning what {@code owned} accepts; neighbours in {@code fakes} replace the world's. */
    private record Worker(Predicate<BlockPos> owned, Map<BlockPos, IFluidHandler> fakes) implements SteamRegions {

        @Override
        public boolean worker() {
            return true;
        }

        @Override
        public boolean owns(ServerLevel level, BlockPos pos) {
            return owned.test(pos);
        }

        @Override
        @Nullable
        public IFluidHandler lookup(ServerLevel level, BlockPos pos, Direction face) {
            return fakes.isEmpty() ? SteamRegions.super.lookup(level, pos, face) : fakes.get(pos);
        }
    }

    private static final class Sink implements IFluidHandler {

        private final AtomicLong held = new AtomicLong();
        @Nullable
        private Runnable onFill;

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return Integer.MAX_VALUE;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return true;
        }

        @Override
        public int fill(FluidStack stack, FluidAction action) {
            if (onFill != null) onFill.run();
            if (action.execute()) held.addAndGet(stack.getAmount());
            return stack.getAmount();
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return FluidStack.EMPTY;
        }
    }

    /** Pipes {@code x = 2 ..}, each with a north face; returns the positions behind those faces. */
    private static List<BlockPos> comb(GameTestHelper helper, int z, int teeth) {
        List<BlockPos> ends = new ArrayList<>();
        for (int x = 2; x < 2 + teeth; x++) {
            pipe(helper, x, z);
            ((SteamMainBlockEntity) helper.getBlockEntity(new BlockPos(x, 2, z))).setConnection(Direction.NORTH, true,
                    false);
            ends.add(helper.absolutePos(new BlockPos(x, 2, z - 1)));
        }
        return ends;
    }

    private static SteamNet net(GameTestHelper helper, int x, int z) {
        return LevelSteamNet.getOrCreate(helper.getLevel()).getNetFromPos(helper.absolutePos(new BlockPos(x, 2, z)));
    }

    private static void under(SteamRegions regions, Runnable test) {
        SteamRegions real = SteamNet.regions;
        SteamNet.regions = regions;
        try {
            test.run();
        } finally {
            SteamNet.regions = real;
        }
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = REGION_BATCH, timeoutTicks = 100)
    public static void steamMainPushesOnWorkersStayInTheirRegionAndTheLevelTickDoesTheRest(GameTestHelper helper) {
        FluidHatchPartMachine[] ends = line(helper, 4, 3);
        BlockPos source = helper.absolutePos(new BlockPos(1, 2, 4));
        BlockPos sink = helper.absolutePos(new BlockPos(5, 2, 4));
        helper.runAfterDelay(3, () -> {
            ServerLevel level = helper.getLevel();
            SteamNet net = net(helper, 3, 4);
            FluidStack steam = SteamGrade.HIGH_PRESSURE.stack(500);
            under(new Worker(pos -> !pos.equals(sink), Map.of()), () -> {
                int took = net.push(level, steam, source, FluidAction.EXECUTE);
                helper.assertTrue(took == 0 && amount(ends[1]) == 0, "reached a foreign sink: " + took);
            });
            under(new Worker(pos -> true, Map.of()), () -> {
                int took = net.push(level, steam, source, FluidAction.EXECUTE);
                helper.assertTrue(took == 500 && amount(ends[1]) == 500, "owned sink: " + took);
            });
            empty(ends[1]);
            add(ends[0], SteamGrade.HIGH_PRESSURE.stack(700));
            Set<BlockPos> leased = new HashSet<>();
            under(new SteamRegions() {
                @Override
                public void lease(ServerLevel world, BlockPos pos) {
                    leased.add(pos);
                }
            }, () -> net.tick(level));
            helper.assertTrue(leased.equals(Set.of(source, sink)), "leased " + leased);
            helper.assertTrue(amount(ends[0]) == 0 && amount(ends[1]) == 700,
                    "source " + amount(ends[0]) + " sink " + amount(ends[1]));
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = REGION_BATCH, timeoutTicks = 100)
    public static void steamMainConcurrentPushesKeepEveryMillibucketAndTheThroughput(GameTestHelper helper) {
        List<BlockPos> ends = comb(helper, 4, 8);
        helper.runAfterDelay(3, () -> {
            ServerLevel level = helper.getLevel();
            SteamNet net = net(helper, 2, 4);
            Map<BlockPos, IFluidHandler> sinks = new HashMap<>();
            for (BlockPos end : ends) sinks.put(end, new Sink());
            ThreadLocal<BlockPos> region = new ThreadLocal<>();
            AtomicLong taken = new AtomicLong();
            List<Throwable> failures = new java.util.concurrent.CopyOnWriteArrayList<>();
            under(new Worker(pos -> pos.equals(region.get()), sinks), () -> {
                List<Thread> threads = new ArrayList<>();
                for (BlockPos end : ends) {
                    Thread thread = new Thread(() -> {
                        region.set(end);
                        for (int i = 0; i < 2_000; i++) {
                            taken.addAndGet(net.push(level, SteamGrade.HIGH_PRESSURE.stack(7), null,
                                    FluidAction.EXECUTE));
                        }
                    });
                    thread.setUncaughtExceptionHandler((t, e) -> failures.add(e));
                    threads.add(thread);
                }
                threads.forEach(Thread::start);
                for (Thread thread : threads) {
                    try {
                        thread.join();
                    } catch (InterruptedException e) {
                        throw new IllegalStateException(e);
                    }
                }
            });
            long received = sinks.values().stream().mapToLong(sink -> ((Sink) sink).held.get()).sum();
            long limit = SteamMainContent.THROUGHPUT.asInt();
            helper.assertTrue(failures.isEmpty(), "threw " + failures);
            helper.assertTrue(received == taken.get() && received == limit,
                    "taken " + taken + " received " + received + " limit " + limit);
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = REGION_BATCH, timeoutTicks = 100)
    public static void steamMainRefusesReentryThroughANeighbourAndASecondMain(GameTestHelper helper) {
        List<BlockPos> first = comb(helper, 4, 2);
        List<BlockPos> second = comb(helper, 8, 2);
        helper.runAfterDelay(3, () -> {
            ServerLevel level = helper.getLevel();
            SteamNet one = net(helper, 2, 4);
            SteamNet two = net(helper, 2, 8);
            helper.assertTrue(one != two, "one net");
            Sink loop = new Sink();
            Sink across = new Sink();
            Sink back = new Sink();
            Sink plain = new Sink();
            Map<BlockPos, IFluidHandler> sinks = Map.of(first.get(0), loop, first.get(1), across, second.get(0), back,
                    second.get(1), plain);
            FluidStack steam = SteamGrade.HIGH_PRESSURE.stack(100);
            long[] inner = { 0, 0 };
            loop.onFill = () -> inner[0] += one.push(level, steam, null, FluidAction.EXECUTE);
            across.onFill = () -> two.push(level, steam, null, FluidAction.EXECUTE);
            back.onFill = () -> inner[1] += one.push(level, steam, null, FluidAction.EXECUTE);
            under(new Worker(pos -> true, sinks), () -> {
                int took = one.push(level, steam, null, FluidAction.EXECUTE);
                helper.assertTrue(took == 100 && loop.held.get() + across.held.get() == 100,
                        "took " + took + " held " + (loop.held.get() + across.held.get()));
                helper.assertTrue(inner[0] == 0 && inner[1] == 0, "re-entered " + inner[0] + " " + inner[1]);
                helper.assertTrue(back.held.get() + plain.held.get() > 0, "second main never ran");
                loop.onFill = across.onFill = back.onFill = null;
                helper.assertTrue(one.push(level, steam, null, FluidAction.EXECUTE) == 100, "guard stuck");
            });
            helper.succeed();
        });
    }
}
