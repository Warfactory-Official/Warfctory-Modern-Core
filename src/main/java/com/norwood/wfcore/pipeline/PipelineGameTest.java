package com.norwood.wfcore.pipeline;

import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.common.block.FluidPipeBlock;
import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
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

    private static int inSpans(PipeAnchorBlockEntity a) {
        int n = 0;
        for (PipeSpan s : a.spans()) {
            if (s.segments == null) continue;
            for (PipeNode seg : s.segments) for (FluidStack t : seg.tanks) n += t.getAmount();
        }
        return n;
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void spanCarriesFluidIntoGtDrum(GameTestHelper h) {
        BlockPos sink = drum(h, 12, 1, 2);
        PipeAnchorBlockEntity a = anchor(h, 2, 2, 2, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 12, 2, 2, Direction.UP);
        PipeLinking.link(a, b, pipe("steel_normal_fluid_pipe"));
        h.assertTrue(a.spanTo(b.getBlockPos()).length == 10, "span length");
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
        PipeLinking.link(a, b, pipe("steel_normal_fluid_pipe"));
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
        PipeLinking.link(a, b, pipe("steel_normal_fluid_pipe"));
        h.assertTrue(PipeLinking.refusal(b, c, pipe("bronze_normal_fluid_pipe")) != null, "mixed material accepted");
        h.assertTrue(PipeLinking.refusal(b, c, pipe("steel_large_fluid_pipe")) != null, "mixed size accepted");
        h.assertTrue(PipeLinking.refusal(b, c, pipe("steel_normal_fluid_pipe")) == null, "same type refused");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void obstructedAndCrossingSpansRefused(GameTestHelper h) {
        PipeAnchorBlockEntity a = anchor(h, 2, 2, 5, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 10, 2, 5, Direction.UP);
        h.setBlock(new BlockPos(6, 2, 5), Blocks.STONE);
        FluidPipeBlock steel = pipe("steel_normal_fluid_pipe");
        h.assertTrue(PipeLinking.refusal(a, b, steel) != null, "obstructed span accepted");
        h.setBlock(new BlockPos(6, 2, 5), Blocks.AIR);
        h.assertTrue(PipeLinking.refusal(a, b, steel) == null, "clear span refused");
        PipeLinking.link(a, b, steel);
        PipeAnchorBlockEntity c = anchor(h, 6, 2, 1, Direction.UP);
        PipeAnchorBlockEntity d = anchor(h, 6, 2, 9, Direction.UP);
        h.assertTrue(PipeLinking.refusal(c, d, steel) != null, "crossing span accepted");
        PipeAnchorBlockEntity e = anchor(h, 6, 5, 1, Direction.UP);
        PipeAnchorBlockEntity f = anchor(h, 6, 5, 9, Direction.UP);
        h.assertTrue(PipeLinking.refusal(e, f, steel) == null, "span passing above refused");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void placingBlockIntoSpanIsCancelled(GameTestHelper h) {
        PipeAnchorBlockEntity a = anchor(h, 2, 2, 5, Direction.UP);
        PipeAnchorBlockEntity b = anchor(h, 10, 2, 5, Direction.UP);
        PipeLinking.link(a, b, pipe("steel_normal_fluid_pipe"));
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
        PipeLinking.link(a, b, pipe("steel_normal_fluid_pipe"));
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
        PipeLinking.link(a, b, pipe("steel_quadruple_fluid_pipe"));
        PipeLinking.link(c, d, pipe("steel_normal_fluid_pipe"));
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
        PipeLinking.link(a, b, pipe("wood_normal_fluid_pipe"));
        BlockPos ap = a.getBlockPos(), bp = b.getBlockPos();
        h.onEachTick(() -> {
            if (h.getLevel().getBlockEntity(ap) instanceof PipeAnchorBlockEntity live) {
                inlet(h, live).fill(new FluidStack(Fluids.LAVA, 1000), GO);
            }
        });
        h.succeedWhen(() -> {
            boolean aGone = !(h.getLevel().getBlockEntity(ap) instanceof PipeAnchorBlockEntity live)
                    || live.spanTo(bp) == null;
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
        h.assertTrue(a.spanTo(b.getBlockPos()) != null, "not linked");
        h.assertTrue(player.getMainHandItem().getCount() == 13, "left " + player.getMainHandItem().getCount());
        BlockPos at = a.getBlockPos();
        h.getLevel().destroyBlock(at, true);
        h.runAfterDelay(2, () -> {
            h.assertTrue(b.spans().isEmpty(), "partner kept span");
            h.assertTrue(b.pipe() == null, "partner kept pipe binding");
            h.assertTrue(dropped(h, at, steel) == 7, "pipes returned " + dropped(h, at, steel));
            h.succeed();
        });
    }
}
