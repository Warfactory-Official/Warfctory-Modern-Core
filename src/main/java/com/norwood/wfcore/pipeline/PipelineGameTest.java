package com.norwood.wfcore.pipeline;

import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.common.block.FluidPipeBlock;
import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.powerline.PylonWiring;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class PipelineGameTest {

    private static final String ARENA = "powerline_arena";
    private static final IFluidHandler.FluidAction GO = IFluidHandler.FluidAction.EXECUTE;

    private static Block gt(String id) {
        Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gtceu", id));
        if (b == Blocks.AIR) throw new IllegalStateException("missing gtceu:" + id);
        return b;
    }

    private static FluidPipeBlock pipe(String id) {
        return (FluidPipeBlock) gt(id);
    }

    /** Anchor at rel, pointing {@code facing} (back = support side). */
    private static PipeAnchorBlockEntity anchor(GameTestHelper h, int x, int y, int z, Direction facing) {
        BlockPos rel = new BlockPos(x, y, z);
        h.setBlock(rel, Pipelines.ANCHOR.get().defaultBlockState().setValue(PipeAnchorBlock.FACING, facing));
        return (PipeAnchorBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(rel));
    }

    private static BlockPos drum(GameTestHelper h, int x, int y, int z) {
        BlockPos rel = new BlockPos(x, y, z);
        h.setBlock(rel, gt("steel_drum"));
        return h.absolutePos(rel);
    }

    private static IFluidHandler handler(GameTestHelper h, BlockPos abs, Direction side) {
        IFluidHandler f = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, abs, side);
        if (f == null) throw new IllegalStateException("no fluid handler at " + abs + " " + side);
        return f;
    }

    private static IFluidHandler inlet(GameTestHelper h, PipeAnchorBlockEntity a) {
        return handler(h, a.getBlockPos(), a.back());
    }

    private static int amount(IFluidHandler f) {
        int n = 0;
        for (int i = 0; i < f.getTanks(); i++) n += f.getFluidInTank(i).getAmount();
        return n;
    }

    private static void link(PipeAnchorBlockEntity a, PipeAnchorBlockEntity b, FluidPipeBlock pipe) {
        PipeLinking.link(a.getLevel(), a.getBlockPos(), b.getBlockPos(), pipe);
    }

    private static Object refusal(PipeAnchorBlockEntity a, PipeAnchorBlockEntity b, FluidPipeBlock pipe) {
        return PipeLinking.refusal(a.getLevel(), a.getBlockPos(), b.getBlockPos(), pipe);
    }

    /** Bare GT pipe at rel, no connections. */
    private static FluidPipeBlockEntity gtPipe(GameTestHelper h, int x, int y, int z, String id) {
        BlockPos rel = new BlockPos(x, y, z);
        h.setBlock(rel, gt(id));
        return (FluidPipeBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(rel));
    }

    private static int held(FluidPipeBlockEntity p) {
        int n = 0;
        for (FluidStack f : p.getContainedFluids()) n += f.getAmount();
        PipeEnd e = PipeEnd.of(p);
        if (e != null) for (FluidStack f : e.tanks()) n += f.getAmount();
        return n;
    }

    private static int inSpans(PipeEnd e) {
        int n = 0;
        for (PipeSpan s : e.spans()) {
            if (s.segments == null) continue;
            for (PipeNode seg : s.segments) for (FluidStack t : seg.tanks) n += t.getAmount();
        }
        return n;
    }

    /** GT pipe -> run -> GT pipe -> anchor -> drum; no anchor at the source. */
    @GameTest(template = ARENA, timeoutTicks = 600)
    public static void runBetweenGtPipesCarriesFluid(GameTestHelper h) {
        FluidPipeBlock steel = pipe("steel_normal_fluid_pipe");
        FluidPipeBlockEntity src = gtPipe(h, 2, 2, 2, "steel_normal_fluid_pipe");
        FluidPipeBlockEntity dst = gtPipe(h, 12, 2, 2, "steel_normal_fluid_pipe");
        BlockPos sink = drum(h, 12, 1, 6);
        PipeAnchorBlockEntity out = anchor(h, 12, 2, 6, Direction.UP);
        PipeLinking.link(h.getLevel(), src.getBlockPos(), dst.getBlockPos(), steel);
        PipeLinking.link(h.getLevel(), dst.getBlockPos(), out.getBlockPos(), steel);
        PipeEnd a = PipeEnd.of(src), b = PipeEnd.of(dst);
        h.assertTrue(a != null && b != null && a.spanTo(dst.getBlockPos()).length == 10, "GT ends not linked");
        IFluidHandler in = src.getTankList(Direction.UP);
        int[] fed = { 0 };
        h.onEachTick(() -> fed[0] += in.fill(new FluidStack(Fluids.WATER, 1000), GO));
        h.succeedWhen(() -> {
            int got = amount(handler(h, sink, Direction.UP));
            h.assertTrue(got > 0, "drum empty");
            int inFlight = held(src) + held(dst) + inSpans(a) + inSpans(b) + amount(inlet(h, out)) + inSpans(out.end());
            h.assertTrue(got + inFlight == fed[0], "not conserved: " + got + " + " + inFlight + " != " + fed[0]);
        });
    }

    @GameTest(template = ARENA)
    public static void gtPipeEndTakesOnlyItsOwnPipe(GameTestHelper h) {
        FluidPipeBlockEntity p = gtPipe(h, 2, 2, 2, "steel_normal_fluid_pipe");
        PipeAnchorBlockEntity b = anchor(h, 8, 2, 2, Direction.UP);
        h.assertTrue(PipeLinking.refusal(h.getLevel(), p.getBlockPos(), b.getBlockPos(), pipe("bronze_normal_fluid_pipe")) != null,
                "foreign material accepted");
        h.assertTrue(PipeLinking.refusal(h.getLevel(), p.getBlockPos(), b.getBlockPos(), pipe("steel_large_fluid_pipe")) != null,
                "foreign size accepted");
        h.assertTrue(PipeLinking.refusal(h.getLevel(), p.getBlockPos(), b.getBlockPos(), pipe("steel_normal_fluid_pipe")) == null,
                "own pipe refused");
        h.assertTrue(PipeEnd.of(p) == null, "refusal check attached an end");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void breakingGtPipeEndDropsRun(GameTestHelper h) {
        FluidPipeBlock steel = pipe("steel_normal_fluid_pipe");
        FluidPipeBlockEntity p = gtPipe(h, 2, 2, 2, "steel_normal_fluid_pipe");
        PipeAnchorBlockEntity b = anchor(h, 9, 2, 2, Direction.UP);
        PipeLinking.link(h.getLevel(), p.getBlockPos(), b.getBlockPos(), steel);
        BlockPos at = p.getBlockPos();
        h.getLevel().destroyBlock(at, false);
        h.runAfterDelay(2, () -> {
            h.assertTrue(b.end().spans().isEmpty(), "partner kept span");
            h.assertTrue(dropped(h, at, steel.asItem()) == 7, "pipes returned " + dropped(h, at, steel.asItem()));
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void lastRunRemovedDetachesGtEnd(GameTestHelper h) {
        FluidPipeBlock steel = pipe("steel_normal_fluid_pipe");
        FluidPipeBlockEntity p = gtPipe(h, 2, 2, 2, "steel_normal_fluid_pipe");
        PipeAnchorBlockEntity b = anchor(h, 9, 2, 2, Direction.UP);
        PipeLinking.link(h.getLevel(), p.getBlockPos(), b.getBlockPos(), steel);
        h.assertTrue(PipeEnd.of(p) != null, "no end");
        PipeEnd.of(p).breakSpan(b.getBlockPos());
        h.assertTrue(PipeEnd.of(p) == null && b.end().spans().isEmpty(), "end kept after last run");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void runOpensGtFaceAndClosesItOnRemoval(GameTestHelper h) {
        FluidPipeBlockEntity p = gtPipe(h, 2, 2, 2, "steel_normal_fluid_pipe");
        PipeAnchorBlockEntity b = anchor(h, 9, 2, 3, Direction.UP);
        h.assertTrue(!p.isConnected(Direction.EAST), "bare pipe open east");
        PipeLinking.link(h.getLevel(), p.getBlockPos(), b.getBlockPos(), pipe("steel_normal_fluid_pipe"));
        h.assertTrue(p.isConnected(Direction.EAST), "run face not opened");
        p.getBlockState().onNeighborChange(h.getLevel(), p.getBlockPos(), p.getBlockPos().east());
        h.assertTrue(p.isConnected(Direction.EAST), "GT closed run face onto air");
        PipeEnd.of(p).breakSpan(b.getBlockPos());
        h.assertTrue(!p.isConnected(Direction.EAST), "run face left open");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void gtFaceTakenRefusesRun(GameTestHelper h) {
        FluidPipeBlock steel = pipe("steel_normal_fluid_pipe");
        FluidPipeBlockEntity p = gtPipe(h, 2, 2, 2, "steel_normal_fluid_pipe");
        FluidPipeBlockEntity q = gtPipe(h, 2, 2, 8, "steel_normal_fluid_pipe");
        gtPipe(h, 3, 2, 8, "steel_normal_fluid_pipe");
        PipeAnchorBlockEntity a = anchor(h, 9, 2, 2, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 9, 2, 3, Direction.UP);
        PipeAnchorBlockEntity c = anchor(h, 9, 2, 8, Direction.UP);
        PipeLinking.link(h.getLevel(), p.getBlockPos(), a.getBlockPos(), steel);
        h.assertTrue(PipeLinking.refusal(h.getLevel(), p.getBlockPos(), b.getBlockPos(), steel) != null,
                "second run on one face accepted");
        h.assertTrue(PipeLinking.refusal(h.getLevel(), q.getBlockPos(), c.getBlockPos(), steel) != null,
                "run onto a face with a GT neighbour accepted");
        h.succeed();
    }

    /** Anchor -> run -> GT pipe; blocked (shuttered) run face refuses, open one fills. */
    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void blockedGtFaceRefusesRunInflow(GameTestHelper h) {
        FluidPipeBlock steel = pipe("steel_normal_fluid_pipe");
        PipeAnchorBlockEntity a1 = anchor(h, 2, 2, 2, Direction.UP), a2 = anchor(h, 2, 2, 6, Direction.UP);
        FluidPipeBlockEntity shut = gtPipe(h, 9, 2, 2, "steel_normal_fluid_pipe");
        FluidPipeBlockEntity open = gtPipe(h, 9, 2, 6, "steel_normal_fluid_pipe");
        PipeLinking.link(h.getLevel(), a1.getBlockPos(), shut.getBlockPos(), steel);
        PipeLinking.link(h.getLevel(), a2.getBlockPos(), open.getBlockPos(), steel);
        shut.setBlocked(Direction.WEST, true);
        IFluidHandler in1 = inlet(h, a1), in2 = inlet(h, a2);
        h.onEachTick(() -> {
            in1.fill(new FluidStack(Fluids.WATER, 1000), GO);
            in2.fill(new FluidStack(Fluids.WATER, 1000), GO);
        });
        h.succeedWhen(() -> {
            h.assertTrue(held(open) > 0, "open face never filled");
            h.assertTrue(held(shut) == 0, "blocked face let " + held(shut) + " in");
        });
    }

    /** GT pipe -> run; wrench-closed run face sends nothing, open one does. */
    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void closedGtFaceStopsRunOutflow(GameTestHelper h) {
        FluidPipeBlock steel = pipe("steel_normal_fluid_pipe");
        FluidPipeBlockEntity closed = gtPipe(h, 2, 2, 2, "steel_normal_fluid_pipe");
        FluidPipeBlockEntity open = gtPipe(h, 2, 2, 6, "steel_normal_fluid_pipe");
        PipeAnchorBlockEntity b1 = anchor(h, 9, 2, 2, Direction.UP), b2 = anchor(h, 9, 2, 6, Direction.UP);
        PipeLinking.link(h.getLevel(), closed.getBlockPos(), b1.getBlockPos(), steel);
        PipeLinking.link(h.getLevel(), open.getBlockPos(), b2.getBlockPos(), steel);
        closed.setConnection(Direction.EAST, false, false);
        closed.getTankList(Direction.UP).fill(new FluidStack(Fluids.WATER, 1000), GO);
        open.getTankList(Direction.UP).fill(new FluidStack(Fluids.WATER, 1000), GO);
        PipeEnd e1 = PipeEnd.of(closed), e2 = PipeEnd.of(open);
        h.succeedWhen(() -> {
            h.assertTrue(inSpans(e2) > 0, "open face sent nothing");
            h.assertTrue(inSpans(e1) == 0 && held(closed) == 1000, "closed face leaked " + inSpans(e1));
        });
    }

    /** Shuttering one face shuts the same face on every pipe of the run, across a span; reopening restores. */
    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void shutterWalksTheWholeRun(GameTestHelper h) {
        FluidPipeBlock steel = pipe("steel_normal_fluid_pipe");
        FluidPipeBlockEntity a = gtPipe(h, 2, 2, 2, "steel_normal_fluid_pipe");
        FluidPipeBlockEntity b = gtPipe(h, 3, 2, 2, "steel_normal_fluid_pipe");
        FluidPipeBlockEntity far = gtPipe(h, 9, 2, 2, "steel_normal_fluid_pipe");
        a.setConnection(Direction.EAST, true, false);
        b.setConnection(Direction.WEST, true, false);
        PipeLinking.link(h.getLevel(), b.getBlockPos(), far.getBlockPos(), steel);
        PipeShutter.apply(h.getLevel(), a.getBlockPos(), Direction.UP, true);
        h.assertTrue(a.isBlocked(Direction.UP) && b.isBlocked(Direction.UP) && far.isBlocked(Direction.UP),
                "run not shuttered");
        h.assertTrue(!a.isBlocked(Direction.DOWN), "other face shuttered");
        PipeShutter.apply(h.getLevel(), far.getBlockPos(), Direction.UP, false);
        h.assertTrue(!a.isBlocked(Direction.UP) && !far.isBlocked(Direction.UP), "run not reopened");
        h.succeed();
    }

    private static int inSpans(PipeAnchorBlockEntity a) {
        return inSpans(a.end());
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void spanCarriesFluidIntoGtDrum(GameTestHelper h) {
        BlockPos sink = drum(h, 12, 1, 2);
        PipeAnchorBlockEntity a = anchor(h, 2, 2, 2, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 12, 2, 2, Direction.UP);
        link(a, b, pipe("steel_normal_fluid_pipe"));
        h.assertTrue(a.end().spanTo(b.getBlockPos()).length == 10, "span length");
        IFluidHandler in = inlet(h, a);
        int[] fed = { 0 };
        h.onEachTick(() -> fed[0] += in.fill(new FluidStack(Fluids.WATER, 1000), GO));
        h.succeedWhen(() -> {
            int got = amount(handler(h, sink, Direction.UP));
            h.assertTrue(got > 0, "drum empty");
            int held = amount(in) + amount(inlet(h, b)) + inSpans(a) + inSpans(b);
            h.assertTrue(got + held == fed[0], "not conserved: " + got + " + " + held + " != " + fed[0]);
        });
    }

    /** Span 12 hops vs line 11; each hop 0..FREQUENCY ticks, random phase. */
    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void spanMatchesHandLaidPipeLatency(GameTestHelper h) {
        BlockPos spanSink = drum(h, 12, 1, 2);
        PipeAnchorBlockEntity a = anchor(h, 2, 2, 2, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 12, 2, 2, Direction.UP);
        link(a, b, pipe("steel_normal_fluid_pipe"));
        BlockPos lineSink = drum(h, 12, 1, 8);
        for (int x = 2; x <= 12; x++) {
            h.setBlock(new BlockPos(x, 2, 8), gt("steel_normal_fluid_pipe"));
        }
        for (int x = 2; x <= 12; x++) {
            PipeBlockEntity<?, ?> p = (PipeBlockEntity<?, ?>) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(x, 2, 8)));
            if (x > 2) p.setConnection(Direction.WEST, true, false);
            if (x < 12) p.setConnection(Direction.EAST, true, false);
        }
        PipeBlockEntity<?, ?> last = (PipeBlockEntity<?, ?>) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(12, 2, 8)));
        last.setConnection(Direction.DOWN, true, false);
        IFluidHandler spanIn = inlet(h, a);
        IFluidHandler lineIn = ((FluidPipeBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(2, 2, 8))))
                .getTankList(Direction.UP);
        long[] first = { -1, -1 };
        h.onEachTick(() -> {
            spanIn.fill(new FluidStack(Fluids.WATER, 1000), GO);
            lineIn.fill(new FluidStack(Fluids.WATER, 1000), GO);
            long t = h.getTick();
            if (first[0] < 0 && amount(handler(h, spanSink, Direction.UP)) > 0) first[0] = t;
            if (first[1] < 0 && amount(handler(h, lineSink, Direction.UP)) > 0) first[1] = t;
            if (first[0] == t && first[1] >= 0 || first[1] == t && first[0] >= 0) {
                WFCore.LOGGER.info("pipeline latency: span {} line {}", first[0], first[1]);
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(first[0] >= 0 && first[1] >= 0, "not arrived: span " + first[0] + " line " + first[1]);
            h.assertTrue(Math.abs(first[0] - first[1]) <= 30, "span " + first[0] + " vs line " + first[1]);
        });
    }

    @GameTest(template = ARENA)
    public static void anchorsOnlyTakeOnePipeType(GameTestHelper h) {
        PipeAnchorBlockEntity a = anchor(h, 2, 2, 2, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 8, 2, 2, Direction.UP);
        PipeAnchorBlockEntity c = anchor(h, 8, 2, 6, Direction.UP);
        link(a, b, pipe("steel_normal_fluid_pipe"));
        h.assertTrue(refusal(b, c, pipe("bronze_normal_fluid_pipe")) != null, "mixed material accepted");
        h.assertTrue(refusal(b, c, pipe("steel_large_fluid_pipe")) != null, "mixed size accepted");
        h.assertTrue(refusal(b, c, pipe("steel_normal_fluid_pipe")) == null, "same type refused");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void obstructedAndCrossingSpansRefused(GameTestHelper h) {
        PipeAnchorBlockEntity a = anchor(h, 2, 2, 5, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 10, 2, 5, Direction.UP);
        h.setBlock(new BlockPos(6, 2, 5), Blocks.STONE);
        FluidPipeBlock steel = pipe("steel_normal_fluid_pipe");
        h.assertTrue(refusal(a, b, steel) != null, "obstructed span accepted");
        h.setBlock(new BlockPos(6, 2, 5), Blocks.AIR);
        h.assertTrue(refusal(a, b, steel) == null, "clear span refused");
        link(a, b, steel);
        PipeAnchorBlockEntity c = anchor(h, 6, 2, 1, Direction.UP);
        PipeAnchorBlockEntity d = anchor(h, 6, 2, 9, Direction.UP);
        h.assertTrue(refusal(c, d, steel) != null, "crossing span accepted");
        PipeAnchorBlockEntity e = anchor(h, 6, 5, 1, Direction.UP);
        PipeAnchorBlockEntity f = anchor(h, 6, 5, 9, Direction.UP);
        h.assertTrue(refusal(e, f, steel) == null, "span passing above refused");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void placingBlockIntoSpanIsCancelled(GameTestHelper h) {
        PipeAnchorBlockEntity a = anchor(h, 2, 2, 5, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 10, 2, 5, Direction.UP);
        link(a, b, pipe("steel_normal_fluid_pipe"));
        h.setBlock(new BlockPos(6, 1, 5), Blocks.STONE);
        h.setBlock(new BlockPos(6, 1, 9), Blocks.STONE);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE, 2));
        place(h, player, new BlockPos(6, 1, 5));
        place(h, player, new BlockPos(6, 1, 9));
        h.assertBlockPresent(Blocks.AIR, new BlockPos(6, 2, 5));
        h.assertBlockPresent(Blocks.STONE, new BlockPos(6, 2, 9));
        h.succeed();
    }

    private static void place(GameTestHelper h, Player player, BlockPos onTopOf) {
        BlockPos abs = h.absolutePos(onTopOf);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs).add(0, 0.5, 0), Direction.UP, abs, false)));
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void shutAnchorHoldsFluid(GameTestHelper h) {
        BlockPos sink = drum(h, 12, 1, 2);
        PipeAnchorBlockEntity a = anchor(h, 2, 2, 2, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 12, 2, 2, Direction.UP);
        link(a, b, pipe("steel_normal_fluid_pipe"));
        BlockPos bp = b.getBlockPos();
        h.getLevel().setBlockAndUpdate(bp, h.getLevel().getBlockState(bp).setValue(PipeAnchorBlock.SHUT, true));
        IFluidHandler in = inlet(h, a);
        h.onEachTick(() -> in.fill(new FluidStack(Fluids.WATER, 1000), GO));
        h.runAfterDelay(150, () -> {
            h.assertTrue(amount(handler(h, sink, Direction.UP)) == 0, "fluid passed a shut anchor");
            h.assertTrue(inSpans(a) > 0, "span never filled");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void multipipeCarriesSeparateFluids(GameTestHelper h) {
        PipeAnchorBlockEntity a = anchor(h, 2, 2, 2, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 8, 2, 2, Direction.UP);
        PipeAnchorBlockEntity c = anchor(h, 2, 2, 8, Direction.UP);
        PipeAnchorBlockEntity d = anchor(h, 8, 2, 8, Direction.UP);
        link(a, b, pipe("steel_quadruple_fluid_pipe"));
        link(c, d, pipe("steel_normal_fluid_pipe"));
        IFluidHandler quad = inlet(h, a), single = inlet(h, c);
        h.assertTrue(quad.fill(new FluidStack(Fluids.WATER, 100), GO) > 0, "quad water");
        h.assertTrue(quad.fill(new FluidStack(Fluids.LAVA, 100), GO) > 0, "quad second fluid");
        h.assertTrue(single.fill(new FluidStack(Fluids.WATER, 100), GO) > 0, "single water");
        h.assertTrue(single.fill(new FluidStack(Fluids.LAVA, 100), GO) == 0, "single took second fluid");
        h.assertTrue(quad.getTanks() == 4, "quad channels " + quad.getTanks());
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 600)
    public static void hotFluidBurnsLowTemperatureSpan(GameTestHelper h) {
        PipeAnchorBlockEntity a = anchor(h, 2, 2, 2, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 8, 2, 2, Direction.UP);
        h.setBlock(new BlockPos(2, 1, 2), Blocks.STONE);
        h.setBlock(new BlockPos(8, 1, 2), Blocks.STONE);
        link(a, b, pipe("wood_normal_fluid_pipe"));
        BlockPos ap = a.getBlockPos(), bp = b.getBlockPos();
        h.onEachTick(() -> {
            if (h.getLevel().getBlockEntity(ap) instanceof PipeAnchorBlockEntity live) {
                inlet(h, live).fill(new FluidStack(Fluids.LAVA, 1000), GO);
            }
        });
        h.succeedWhen(() -> {
            boolean aGone = !(h.getLevel().getBlockEntity(ap) instanceof PipeAnchorBlockEntity live)
                    || live.end().spanTo(bp) == null;
            h.assertTrue(aGone, "wood span survived lava");
        });
    }

    private static int dropped(GameTestHelper h, BlockPos around, Item item) {
        int n = 0;
        for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(around).inflate(3))) {
            if (e.getItem().is(item)) n += e.getItem().getCount();
        }
        return n;
    }

    @GameTest(template = ARENA)
    public static void linkingCostsOnePipePerMetre(GameTestHelper h) {
        PipeAnchorBlockEntity a = anchor(h, 2, 2, 2, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 9, 2, 2, Direction.UP);
        Item steel = gt("steel_normal_fluid_pipe").asItem();
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(steel, 20));
        BlockState sa = h.getLevel().getBlockState(a.getBlockPos()), sb = h.getLevel().getBlockState(b.getBlockPos());
        PipeLinking.use(player.getMainHandItem(), h.getLevel(), a.getBlockPos(), sa, player);
        PipeLinking.use(player.getMainHandItem(), h.getLevel(), b.getBlockPos(), sb, player);
        h.assertTrue(a.end().spanTo(b.getBlockPos()) != null, "not linked");
        h.assertTrue(player.getMainHandItem().getCount() == 13, "left " + player.getMainHandItem().getCount());
        BlockPos at = a.getBlockPos();
        h.getLevel().destroyBlock(at, true);
        h.runAfterDelay(2, () -> {
            h.assertTrue(b.end().spans().isEmpty(), "partner kept span");
            h.assertTrue(b.pipe() == null, "partner kept pipe binding");
            h.assertTrue(dropped(h, at, steel) == 7, "pipes returned " + dropped(h, at, steel));
            h.succeed();
        });
    }

    /** Probe path: client pick -> (cell, key) -> server resolution. */
    private static PipeLinking.Aim probeAim(GameTestHelper h, Player player) {
        PipeLinking.Aim picked = PipeLinking.aim(h.getLevel(), player.getEyePosition(), player.getLookAngle(),
                player.blockInteractionRange());
        if (picked == null) throw new IllegalStateException("span not aimed");
        PipeLinking.Aim aim = PipeLinking.atCell(h.getLevel(), PipeLinking.insertCell(picked),
                PipeLinking.key(picked.owner(), picked.other()));
        if (aim == null) throw new IllegalStateException("cell/key not resolved");
        return aim;
    }

    private static Player aimer(GameTestHelper h, Vec3 relEye, Vec3 relTarget) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        Vec3 eye = h.absoluteVec(relEye);
        p.moveTo(eye.x, eye.y - p.getEyeHeight(), eye.z);
        p.lookAt(EntityAnchorArgument.Anchor.EYES, h.absoluteVec(relTarget));
        return p;
    }

    @GameTest(template = ARENA)
    public static void spanPastOldTenMetreCapLinks(GameTestHelper h) {
        PipeAnchorBlockEntity a = anchor(h, 1, 2, 2, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 18, 2, 2, Direction.UP);
        FluidPipeBlock steel = pipe("steel_normal_fluid_pipe");
        h.assertTrue(refusal(a, b, steel) == null, "17 m refused");
        link(a, b, steel);
        h.assertTrue(a.end().spanTo(b.getBlockPos()).length == 17, "length");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void wrenchTakesDownAimedSpan(GameTestHelper h) {
        PipeAnchorBlockEntity a = anchor(h, 2, 2, 5, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 12, 2, 5, Direction.UP);
        PipeAnchorBlockEntity c = anchor(h, 2, 2, 9, Direction.UP);
        FluidPipeBlock steel = pipe("steel_normal_fluid_pipe");
        link(a, b, steel);
        link(a, c, steel);
        Player player = aimer(h, new Vec3(7.5, 2.5, 8.5), new Vec3(7.5, 2.5, 5.5));
        PipeLinking.takeDown(h.getLevel(), probeAim(h, player), player);
        h.assertTrue(a.end().spanTo(b.getBlockPos()) == null && b.end().spans().isEmpty(), "span kept");
        h.assertTrue(a.end().spanTo(c.getBlockPos()) != null, "other span cut");
        h.assertTrue(dropped(h, h.absolutePos(new BlockPos(7, 2, 5)), steel.asItem()) == 10, "pipes returned");
        h.succeed();
    }

    /** a(2,2,2)-b(12,2,6): 11 -> 6 + 6; X = cell on the line at t = 0.5. */
    @GameTest(template = ARENA)
    public static void insertedAnchorSplitsRunKeepingFluid(GameTestHelper h) {
        PipeAnchorBlockEntity a = anchor(h, 2, 2, 2, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 12, 2, 6, Direction.UP);
        FluidPipeBlock steel = pipe("steel_normal_fluid_pipe");
        link(a, b, steel);
        PipeSpan old = a.end().spanTo(b.getBlockPos());
        h.assertTrue(old.segments != null && old.length == 11, "owner/length");
        int total = 0;
        for (int k = 0; k < old.length; k++) {
            old.segments[k].tanks[0] = new FluidStack(Fluids.WATER, 10 + k);
            total += 10 + k;
        }
        Player player = aimer(h, new Vec3(7.5, 2.5, 8.5), new Vec3(7.5, 2.5, 4.5));
        ItemStack anchors = new ItemStack(Pipelines.ANCHOR.get(), 2);
        player.getInventory().add(new ItemStack(steel, 1));
        PipeLinking.insertAnchor(h.getLevel(), probeAim(h, player), player, anchors);

        BlockPos xp = h.absolutePos(new BlockPos(7, 2, 4));
        h.assertTrue(h.getLevel().getBlockEntity(xp) instanceof PipeAnchorBlockEntity, "no anchor at X");
        PipeAnchorBlockEntity x = (PipeAnchorBlockEntity) h.getLevel().getBlockEntity(xp);
        h.assertTrue(a.end().spanTo(b.getBlockPos()) == null, "old span kept");
        h.assertTrue(a.end().spanTo(xp) != null && x.end().spanTo(b.getBlockPos()) != null, "not split");
        h.assertTrue(a.end().spanTo(xp).length == 6 && x.end().spanTo(b.getBlockPos()).length == 6, "lengths");
        h.assertTrue(anchors.getCount() == 1, "anchor not consumed");
        h.assertTrue(PylonWiring.count(player.getInventory(), steel.asItem()) == 0, "extra pipe not consumed");
        int now = inSpans(a) + inSpans(x) + inSpans(b);
        h.assertTrue(now == total, "fluid " + now + " != " + total);
        h.assertTrue(a.end().spanTo(xp).segments[0].tanks[0].getAmount() == 10, "order lost at A");
        h.succeed();
    }

    /** Steel normal run along x at rel y=2.5, z=2.5; anchors on stone. */
    private static PipeAnchorBlockEntity[] raisedRun(GameTestHelper h) {
        PipeAnchorBlockEntity a = anchor(h, 2, 2, 2, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 8, 2, 2, Direction.UP);
        h.setBlock(new BlockPos(2, 1, 2), Blocks.STONE);
        h.setBlock(new BlockPos(8, 1, 2), Blocks.STONE);
        link(a, b, pipe("steel_normal_fluid_pipe"));
        return new PipeAnchorBlockEntity[] { a, b };
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void mobLandsOnRun(GameTestHelper h) {
        raisedRun(h);
        Pig pig = h.spawn(EntityType.PIG, new Vec3(5.5, 5, 2.5));
        pig.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        double top = h.absoluteVec(new Vec3(0, 2.5, 0)).y;
        h.succeedWhen(() -> h.assertTrue(pig.onGround() && pig.getY() > top, "pig at " + pig.getY() + ", run top > " + top));
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void hotRunBurnsMobOnIt(GameTestHelper h) {
        PipeAnchorBlockEntity[] ab = raisedRun(h);
        BlockPos ap = ab[0].getBlockPos();
        Pig pig = h.spawn(EntityType.PIG, new Vec3(5.5, 3.2, 2.5));
        pig.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        h.onEachTick(() -> {
            if (h.getLevel().getBlockEntity(ap) instanceof PipeAnchorBlockEntity live) {
                inlet(h, live).fill(new FluidStack(Fluids.LAVA, 1000), GO);
            }
        });
        h.succeedWhen(() -> h.assertTrue(pig.getHealth() < pig.getMaxHealth(), "pig unhurt"));
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void mobCannotWalkThroughDiagonalRun(GameTestHelper h) {
        PipeAnchorBlockEntity a = anchor(h, 2, 0, 2, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 6, 0, 8, Direction.UP);
        link(a, b, pipe("steel_quadruple_fluid_pipe"));
        Vec3 from = h.absoluteVec(new Vec3(2.5, 0.5, 2.5)), dir = h.absoluteVec(new Vec3(6.5, 0.5, 8.5)).subtract(from);
        Pig pig = h.spawn(EntityType.PIG, new Vec3(6.5, 0, 3.5));
        Vec3 push = new Vec3(-0.15, 0, 0.15);
        h.onEachTick(() -> pig.setDeltaMovement(push.x, pig.getDeltaMovement().y, push.z));
        h.runAfterDelay(60, () -> {
            Vec3 rel = pig.position().subtract(from);
            h.assertTrue(dir.x * rel.z - dir.z * rel.x < 0, "pig crossed run: " + pig.position());
            h.succeed();
        });
    }
}
