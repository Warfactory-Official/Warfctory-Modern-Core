package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.common.block.CableBlock;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class PowerLineGameTest {

    private static final String ARENA = "powerline_arena";
    private static final int LV = 32;
    private static final int MV = 128;

    static Block gt(String id) {
        Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gtceu", id));
        if (b == Blocks.AIR) throw new IllegalStateException("missing gtceu:" + id);
        return b;
    }

    static PylonBlockEntity pylon(GameTestHelper h, int x, int y, int z, PylonKind kind) {
        BlockState state = PowerLines.PYLONS.get(kind).get().defaultBlockState();
        BlockPos rel = new BlockPos(x, y, z);
        h.setBlock(rel, state);
        BlockPos abs = h.absolutePos(rel);
        state.getBlock().setPlacedBy(h.getLevel(), abs, state, null, ItemStack.EMPTY);
        return (PylonBlockEntity) h.getLevel().getBlockEntity(abs);
    }

    static void cable(GameTestHelper h, int x, int y, int z, String id, Direction... sides) {
        BlockPos rel = new BlockPos(x, y, z);
        h.setBlock(rel, gt(id));
        PipeBlockEntity<?, ?> pipe = (PipeBlockEntity<?, ?>) h.getLevel().getBlockEntity(h.absolutePos(rel));
        for (Direction d : sides) pipe.setConnection(d, true, false);
    }

    static BlockPos furnace(GameTestHelper h, int x, int y, int z) {
        BlockPos rel = new BlockPos(x, y, z);
        h.setBlock(rel, gt("lv_electric_furnace"));
        return h.absolutePos(rel);
    }

    static IEnergyContainer energy(GameTestHelper h, BlockPos abs, Direction side) {
        IEnergyContainer c = GTCapabilityHelper.getEnergyContainer(h.getLevel(), abs, side);
        if (c == null) throw new IllegalStateException("no energy container at " + abs + " " + side);
        return c;
    }

    private static void link(PylonBlockEntity a, PylonBlockEntity b, String wire) {
        link(a, 0, b, 0, wire);
    }

    private static void link(PylonBlockEntity a, int na, PylonBlockEntity b, int nb, String wire) {
        int length = (int) Math.ceil(a.mounts()[na].distanceTo(b.mounts()[nb]));
        PylonWiring.link(a, na, b, nb, new Wire.Dc((CableBlock) gt(wire)), length);
    }

    private static Span span(PylonBlockEntity a, PylonBlockEntity b) {
        return a.span(0, b.getBlockPos(), 0);
    }

    private static int loss(String wire) {
        return ((CableBlock) gt(wire)).createProperties(gt(wire).defaultBlockState(), null).getLossPerBlock();
    }

    @GameTest(template = ARENA)
    public static void spanCarriesEnergyIntoGtMachine(GameTestHelper h) {
        PylonBlockEntity a = pylon(h, 2, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = pylon(h, 12, 1, 2, PylonKind.PYLON_WOOD);
        cable(h, 1, 1, 2, "tin_single_cable", Direction.EAST);
        cable(h, 13, 1, 2, "tin_single_cable", Direction.WEST, Direction.EAST);
        BlockPos sink = furnace(h, 14, 1, 2);
        link(a, b, "tin_single_cable");
        h.assertTrue(span(a, b).length == 10, "span length");

        h.runAfterDelay(2, () -> {
            long amps = energy(h, h.absolutePos(new BlockPos(1, 1, 2)), Direction.EAST)
                    .acceptEnergyFromNetwork(Direction.WEST, LV, 1);
            long stored = energy(h, sink, Direction.WEST).getEnergyStored();
            long expected = LV - (long) loss("tin_single_cable") * (1 + 10 + 1);
            h.assertTrue(amps == 1, "amps accepted " + amps);
            h.assertTrue(stored == expected, "furnace stored " + stored + " != " + expected);
            h.succeed();
        });
    }

    /** Re-entry guard must not block a chain; first push precedes GT net join (stale-exit regression). */
    @GameTest(template = ARENA)
    public static void chainedLinesThroughGtCableDeliver(GameTestHelper h) {
        PylonBlockEntity a = pylon(h, 1, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = pylon(h, 6, 1, 2, PylonKind.PYLON_WOOD);
        cable(h, 7, 1, 2, "tin_single_cable", Direction.WEST, Direction.EAST);
        PylonBlockEntity c = pylon(h, 8, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity d = pylon(h, 13, 1, 2, PylonKind.PYLON_WOOD);
        cable(h, 14, 1, 2, "tin_single_cable", Direction.WEST, Direction.EAST);
        BlockPos sink = furnace(h, 15, 1, 2);
        link(a, b, "tin_single_cable");
        link(c, d, "tin_single_cable");

        IEnergyContainer in = energy(h, a.getBlockPos(), Direction.WEST);
        in.acceptEnergyFromNetwork(Direction.WEST, LV, 1);
        h.runAfterDelay(2, () -> {
            long amps = in.acceptEnergyFromNetwork(Direction.WEST, LV, 1);
            long stored = energy(h, sink, Direction.WEST).getEnergyStored();
            long expected = LV - (long) loss("tin_single_cable") * (5 + 1 + 5 + 1);
            h.assertTrue(amps == 1, "amps accepted " + amps);
            h.assertTrue(stored == expected, "furnace stored " + stored + " != " + expected);
            h.succeed();
        });
    }

    private static PylonBlockEntity[] overvoltedLine(GameTestHelper h, String wire) {
        PylonBlockEntity a = pylon(h, 2, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = pylon(h, 12, 1, 2, PylonKind.PYLON_WOOD);
        cable(h, 13, 1, 2, "tin_single_cable", Direction.WEST, Direction.EAST);
        BlockPos sink = furnace(h, 14, 1, 2);
        link(a, b, wire);
        h.onEachTick(() -> {
            IEnergyContainer furnace = energy(h, sink, Direction.WEST);
            furnace.removeEnergy(furnace.getEnergyStored());
            energy(h, a.getBlockPos(), Direction.WEST).acceptEnergyFromNetwork(Direction.WEST, MV, 1);
        });
        return new PylonBlockEntity[] { a, b };
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void overvoltageBurnsSpan(GameTestHelper h) {
        PylonBlockEntity[] line = overvoltedLine(h, "tin_single_wire");
        h.succeedWhen(() -> {
            h.assertTrue(line[0].spans().isEmpty(), "near end still spanned");
            h.assertTrue(line[1].spans().isEmpty(), "far end still spanned");
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void overvoltageMeltsInsulation(GameTestHelper h) {
        PylonBlockEntity[] line = overvoltedLine(h, "tin_single_cable");
        h.succeedWhen(() -> {
            Span near = span(line[0], line[1]);
            Span far = span(line[1], line[0]);
            h.assertTrue(near != null && far != null, "span burned before insulation melted");
            h.assertTrue(!near.insulated() && !far.insulated(), "still insulated");
            h.assertTrue(near.wire.equals(new Wire.Dc((CableBlock) gt("tin_single_wire"))), "wrong bare wire " + near.wire);
        });
    }

    private static Pig pigUnderSpan(GameTestHelper h, PylonBlockEntity a, PylonBlockEntity b, String wire) {
        link(a, b, wire);
        Span span = span(a, b);
        Vec3 mid = span.point(a.getBlockPos(), 0.5f);
        Pig pig = EntityType.PIG.create(h.getLevel());
        pig.moveTo(mid.x, mid.y - pig.getBbHeight() / 2, mid.z);
        pig.setNoAi(true);
        pig.setNoGravity(true);
        h.getLevel().addFreshEntity(pig);
        return pig;
    }

    private static void energise(GameTestHelper h, PylonBlockEntity a, BlockPos sink) {
        h.onEachTick(() -> {
            IEnergyContainer furnace = energy(h, sink, Direction.WEST);
            furnace.removeEnergy(furnace.getEnergyStored());
            energy(h, a.getBlockPos(), Direction.WEST).acceptEnergyFromNetwork(Direction.WEST, LV, 1);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void liveBareSpanZapsEntity(GameTestHelper h) {
        PylonBlockEntity a = pylon(h, 2, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = pylon(h, 12, 1, 2, PylonKind.PYLON_WOOD);
        cable(h, 13, 1, 2, "tin_single_cable", Direction.WEST, Direction.EAST);
        BlockPos sink = furnace(h, 14, 1, 2);
        Pig pig = pigUnderSpan(h, a, b, "tin_single_wire");
        energise(h, a, sink);
        h.succeedWhen(() -> h.assertTrue(pig.getHealth() < pig.getMaxHealth(), "pig not zapped"));
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void insulatedSpanDoesNotZap(GameTestHelper h) {
        PylonBlockEntity a = pylon(h, 2, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = pylon(h, 12, 1, 2, PylonKind.PYLON_WOOD);
        cable(h, 13, 1, 2, "tin_single_cable", Direction.WEST, Direction.EAST);
        BlockPos sink = furnace(h, 14, 1, 2);
        Pig pig = pigUnderSpan(h, a, b, "tin_single_cable");
        energise(h, a, sink);
        h.runAfterDelay(60, () -> {
            h.assertTrue(pig.getHealth() == pig.getMaxHealth(), "insulated span zapped");
            h.succeed();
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
    public static void breakingPylonReturnsWireAndUnlinksPartner(GameTestHelper h) {
        PylonBlockEntity a = pylon(h, 2, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = pylon(h, 12, 1, 2, PylonKind.PYLON_WOOD);
        link(a, b, "tin_single_wire");
        BlockPos at = a.getBlockPos();
        h.getLevel().destroyBlock(at.above(2), true);
        h.runAfterDelay(2, () -> {
            h.assertTrue(b.spans().isEmpty(), "partner kept span");
            h.assertTrue(h.getLevel().getBlockState(at).isAir(), "core survived part break");
            h.assertTrue(h.getLevel().getBlockState(at.above(4)).isAir(), "top part survived");
            h.assertTrue(dropped(h, at, gt("tin_single_wire").asItem()) == 10, "wire returned");
            h.assertTrue(dropped(h, at, PowerLines.PYLONS.get(PylonKind.PYLON_WOOD).get().asItem()) == 1, "pylon drop");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void linkingCostsOneWirePerMetre(GameTestHelper h) {
        PylonBlockEntity a = pylon(h, 2, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = pylon(h, 12, 1, 2, PylonKind.PYLON_WOOD);
        Item tin = gt("tin_single_wire").asItem();
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tin, 9));
        PylonWiring.use(player.getMainHandItem(), h.getLevel(), a.getBlockPos(), player);
        PylonWiring.use(player.getMainHandItem(), h.getLevel(), b.getBlockPos(), player);
        h.assertTrue(span(a, b) == null, "linked with too little wire");
        h.assertTrue(player.getMainHandItem().getCount() == 9, "short link consumed " + (9 - player.getMainHandItem().getCount()));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tin, 20));
        PylonWiring.use(player.getMainHandItem(), h.getLevel(), b.getBlockPos(), player);
        h.assertTrue(span(a, b) != null, "not linked");
        h.assertTrue(player.getMainHandItem().getCount() == 10, "left " + player.getMainHandItem().getCount());
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void substationCornerPortsExposeGtEnergy(GameTestHelper h) {
        PylonBlockEntity s = pylon(h, 8, 1, 5, PylonKind.SUBSTATION);
        ServerLevel level = h.getLevel();
        BlockPos core = s.getBlockPos();
        int ports = 0, faces = 0;
        for (int x = -1; x <= 1; x++) {
            for (int z = -2; z <= 2; z++) {
                BlockPos cell = core.offset(x, 0, z);
                h.assertTrue(PowerLines.isPowerline(level.getBlockState(cell)), "footprint hole at " + cell);
                for (Direction d : Direction.values()) {
                    faces++;
                    if (GTCapabilityHelper.getEnergyContainer(level, cell, d) != null) ports++;
                }
            }
        }
        h.assertTrue(ports == 8, "ports " + ports + "/" + faces);
        h.assertTrue(PowerLines.isPowerline(level.getBlockState(core.offset(1, 4, 2))), "roof cell");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void largePylonNodesAreSeparateCircuits(GameTestHelper h) {
        PylonBlockEntity large = pylon(h, 10, 0, 6, PylonKind.LARGE);
        PylonBlockEntity src = pylon(h, 2, 1, 6, PylonKind.PYLON_WOOD);
        PylonBlockEntity live = pylon(h, 17, 1, 9, PylonKind.PYLON_WOOD);
        PylonBlockEntity dead = pylon(h, 17, 1, 3, PylonKind.PYLON_WOOD);
        cable(h, 1, 1, 6, "tin_single_cable", Direction.EAST);
        cable(h, 18, 1, 9, "tin_single_cable", Direction.WEST, Direction.EAST);
        cable(h, 18, 1, 3, "tin_single_cable", Direction.WEST, Direction.EAST);
        BlockPos liveSink = furnace(h, 19, 1, 9);
        BlockPos deadSink = furnace(h, 19, 1, 3);
        link(src, 0, large, 0, "tin_single_cable");
        link(large, 0, live, 0, "tin_single_cable");
        link(large, 1, dead, 0, "tin_single_cable");

        h.runAfterDelay(2, () -> {
            long amps = energy(h, h.absolutePos(new BlockPos(1, 1, 6)), Direction.EAST)
                    .acceptEnergyFromNetwork(Direction.WEST, LV, 1);
            h.assertTrue(amps == 1, "amps accepted " + amps);
            h.assertTrue(energy(h, liveSink, Direction.WEST).getEnergyStored() > 0, "node 0 circuit unpowered");
            h.assertTrue(energy(h, deadSink, Direction.WEST).getEnergyStored() == 0, "node 1 circuit leaked");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void aimedNodeFollowsLook(GameTestHelper h) {
        PylonBlockEntity large = pylon(h, 10, 0, 6, PylonKind.LARGE);
        Vec3[] m = large.mounts();
        for (int i = 0; i < m.length; i++) {
            Vec3 eye = m[i].add(-8, -3, 0);
            int got = large.aimedNode(eye, m[i].subtract(eye).normalize());
            h.assertTrue(got == i, "aimed " + i + " got " + got);
        }
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void nodeCarriesOneWire(GameTestHelper h) {
        PylonBlockEntity a = pylon(h, 2, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = pylon(h, 8, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity c = pylon(h, 14, 1, 2, PylonKind.PYLON_WOOD);
        link(a, b, "tin_single_wire");
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(gt("copper_single_wire").asItem(), 64));
        PylonWiring.use(player.getMainHandItem(), h.getLevel(), b.getBlockPos(), player);
        PylonWiring.use(player.getMainHandItem(), h.getLevel(), c.getBlockPos(), player);
        h.assertTrue(span(b, c) == null, "second wire joined the run");
        Player retry = h.makeMockPlayer(GameType.SURVIVAL);
        retry.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(gt("tin_single_wire").asItem(), 64));
        PylonWiring.use(retry.getMainHandItem(), h.getLevel(), b.getBlockPos(), retry);
        PylonWiring.use(retry.getMainHandItem(), h.getLevel(), c.getBlockPos(), retry);
        h.assertTrue(span(b, c) != null, "same wire refused");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void cutterCutsAimedSpanOnly(GameTestHelper h) {
        PylonBlockEntity a = pylon(h, 2, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = pylon(h, 12, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity c = pylon(h, 2, 1, 10, PylonKind.PYLON_WOOD);
        link(a, b, "tin_single_cable");
        link(a, c, "tin_single_cable");
        Span s = span(a, b);
        BlockPos holder = Span.owner(a.getBlockPos(), b.getBlockPos()) ? a.getBlockPos() : b.getBlockPos();
        Vec3 mid = (holder.equals(a.getBlockPos()) ? s : span(b, a)).point(holder, 0.5f);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(mid.x, mid.y - player.getEyeHeight(), mid.z + 3);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, mid);
        PylonWiring.Aim picked = PylonWiring.aim(h.getLevel(), player.getEyePosition(), player.getLookAngle(),
                player.blockInteractionRange());
        h.assertTrue(picked != null, "wire not aimed");
        PylonWiring.Aim aim = PylonWiring.atCell(h.getLevel(), BlockPos.containing(picked.point()),
                PylonWiring.key(picked.holder(), picked.span()));
        h.assertTrue(aim != null, "cell/key not resolved");
        PylonWiring.cutSpan(h.getLevel(), aim, player);
        h.assertTrue(span(a, b) == null && span(b, a) == null, "span kept");
        h.assertTrue(span(a, c) != null, "other span cut");
        Item tin = gt("tin_single_cable").asItem();
        int n = 0;
        for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(BlockPos.containing(mid)).inflate(2))) {
            if (e.getItem().is(tin)) n += e.getItem().getCount();
        }
        h.assertTrue(n == s.length, "wire returned " + n + " != " + s.length);
        h.succeed();
    }
}
