package com.norwood.wfcore.rack;

import com.wf.wflib.explosion.api.ExplosionAEF;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import java.util.function.Consumer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import net.minecraft.world.level.ChunkPos;
import com.flansmod.warforge.common.WarForgeMod;
import com.flansmod.warforge.common.faction.ClaimType;
import com.flansmod.warforge.common.util.DimBlockPos;
import com.flansmod.warforge.server.ClaimRegistry;
import com.flansmod.warforge.server.Faction;
import com.flansmod.warforge.server.FactionRegistry;
import com.norwood.wfcore.integration.warforge.WarforgeChunkUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationProvider;
import com.gregtechceu.gtceu.common.blockentity.OpticalPipeBlockEntity;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.machines.GTResearchMachines;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFItems;
import com.norwood.wfcore.common.data.WFMachines;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class ServerRackGameTest {

    private static final String ARENA = "powerline_arena_wide";

    private record Rack(GameTestHelper helper, ServerRackMachine machine, BlockPos power, BlockPos data, Player player) {

        void click(int shelf, int slot, ItemStack held) {
            player.setItemInHand(InteractionHand.MAIN_HAND, held);
            if (slot < 0) {
                machine.slide(player, shelf);
            } else {
                machine.swap(player, shelf * RackAim.SLOTS + slot, RackCard.of(held));
            }
        }

        void fill(int tier, RackCard.Kind... shelfByShelf) {
            for (int i = 0; i < shelfByShelf.length; i++) {
                if (i % RackAim.SLOTS == 0) {
                    click(i / RackAim.SLOTS, -1, ItemStack.EMPTY);
                }
                if (shelfByShelf[i] != null) {
                    click(i / RackAim.SLOTS, i % RackAim.SLOTS, card(shelfByShelf[i], tier));
                }
            }
            machine.slide(player, machine.getOpenShelf());
        }

        void charge() {
            var energy = GTCapabilityHelper.getEnergyContainer(helper.getLevel(), power, null);
            energy.changeEnergy(energy.getEnergyCapacity() - energy.getEnergyStored());
        }

        int request(int cwut) {
            return GTCapabilityHelper.getOpticalComputationProvider(helper.getLevel(), data,
                    machine.getFrontFacing().getOpposite()).requestCWUt(cwut, false, new HashSet<>());
        }
    }

    private static final RackCard.Kind C = RackCard.Kind.CPU, R = RackCard.Kind.RAM, F = RackCard.Kind.FAN;
    private static final RackCard.Kind[] BALANCED = { C, C, R, C, C, F, C, C, R, C, C, F };

    private static ItemStack card(RackCard.Kind kind, int tier) {
        return RackCard.ALL.stream().filter(c -> c.kind() == kind && c.tier() == tier).findFirst()
                .map(c -> WFItems.RACK_CARDS.get(c).asStack()).orElseThrow();
    }

    private static BlockState facing(Block block, Direction front) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, front) :
                state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
    }

    private static Rack build(GameTestHelper helper, BlockPos at, Direction front) {
        return build(helper, at, front, true);
    }

    private static Rack build(GameTestHelper helper, BlockPos at, Direction front, boolean hatch) {
        ServerLevel level = helper.getLevel();
        BlockPos controller = helper.absolutePos(at).above(2);
        Direction back = front.getOpposite();
        BlockPos behind = controller.relative(back);
        BlockPos power = behind.below(2), data = behind.below();
        for (int side = -1; side <= 1; side++) {
            for (int y = 0; y < 3; y++) {
                for (int depth = 0; depth < 2; depth++) {
                    BlockPos pos = controller.relative(front.getClockWise(), side).below(y).relative(back, depth);
                    BlockState state = pos.equals(controller) ? facing(WFMachines.SERVER_RACK.getBlock(), front) :
                            pos.equals(power) ? facing(GTMachines.ENERGY_INPUT_HATCH[GTValues.EV].getBlock(), back) :
                            hatch && pos.equals(data) ? facing(GTResearchMachines.COMPUTATION_HATCH_TRANSMITTER.getBlock(), back) :
                            WFBlocks.SERVER_RACK_CASING.getDefaultState();
                    level.setBlockAndUpdate(pos, state);
                }
            }
        }
        return new Rack(helper, (ServerRackMachine) level.getBlockEntity(controller), power, data,
                helper.makeMockPlayer(GameType.SURVIVAL));
    }

    private static void set(ServerRackMachine rack, String field, double value) {
        try {
            var f = ServerRackMachine.class.getDeclaredField(field);
            f.setAccessible(true);
            f.setDouble(rack, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** What an MV player builds: MV hatches, copper cable. */
    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void anMvRackServesOverCopperCable(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Direction front = Direction.SOUTH, back = front.getOpposite();
        Rack rack = build(helper, new BlockPos(6, 3, 12), front, false);
        level.setBlockAndUpdate(rack.data, facing(WFMachines.MV_COMPUTATION_TRANSMISSION_HATCH.getBlock(), back));
        BlockPos far = rack.data.relative(back, 4);
        level.setBlockAndUpdate(far, facing(WFMachines.MV_COMPUTATION_RECEPTION_HATCH.getBlock(), front));
        for (int i = 1; i < 4; i++) {
            level.setBlockAndUpdate(rack.data.relative(back, i), WFBlocks.COPPER_NETWORK_CABLE.getDefaultState());
        }
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    for (int i = 1; i < 4; i++) {
                        ((OpticalPipeBlockEntity) level.getBlockEntity(rack.data.relative(back, i))).setConnection(back, true, false);
                    }
                    ((OpticalPipeBlockEntity) level.getBlockEntity(rack.data.relative(back))).setConnection(front, true, false);
                })
                .thenWaitUntil(() -> helper.assertTrue(rack.machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    rack.charge();
                    rack.fill(GTValues.MV, C, C, R, C, C, F);
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    var received = GTCapabilityHelper.getOpticalComputationProvider(level, far, front);
                    helper.assertValueEqual(received.getMaxCWUt(new HashSet<>()), 64, "CWU/t offered");
                    helper.assertValueEqual(received.requestCWUt(20, false, new HashSet<>()), 20, "CWU/t served");
                })
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void theRackFormsFacingEveryWay(GameTestHelper helper) {
        List<Rack> racks = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            racks.add(build(helper, new BlockPos(6 + 9 * i, 3, 8), Direction.from2DDataValue(i)));
        }
        helper.succeedWhen(() -> racks.forEach(rack -> {
            helper.assertTrue(rack.machine.isFormed(), rack.machine.getFrontFacing() + " not formed");
            helper.assertTrue(rack.machine.getHiddenBlocks().stream().distinct()
                    .filter(pos -> !helper.getLevel().getBlockState(pos).isAir()).count() == 9, "hides the wrong blocks");
        }));
    }

    @GameTest(template = ARENA)
    public static void clicksFindTheShelfAndTheCard(GameTestHelper helper) {
        BlockPos at = new BlockPos(100, 70, -40);
        for (int i = 0; i < 4; i++) {
            Direction front = Direction.from2DDataValue(i);
            Vec3 right = Vec3.atLowerCornerOf(RackAim.right(front).getNormal());
            Vec3 ahead = Vec3.atLowerCornerOf(front.getNormal());
            Vec3 middle = Vec3.atCenterOf(at);
            float[] shut = new float[RackAim.SHELVES], third = { 0, 0, RackAim.TRAVEL, 0 }, top = { RackAim.TRAVEL, 0, 0, 0 }, tipped = { 1, 0, 0, 0 };
            Vec3 eye = middle.add(ahead.scale(2.5));
            RackAim shelf = RackAim.at(at, front, shut, shut, eye, middle.add(ahead.scale(0.5)).add(0, -0.5, 0).subtract(eye).normalize(), 5);
            helper.assertTrue(shelf != null && shelf.shelf() == 0 && shelf.slot() == -1, front + " " + shelf);
            RackAim glass = RackAim.at(at, front, shut, shut, eye, ahead.scale(-1), 5);
            helper.assertTrue(glass != null && glass.shelf() == RackAim.DISPLAY, front + " display " + glass);
            for (int slot = 0; slot < RackAim.SLOTS; slot++) {
                Vec3 card = middle.add(ahead.scale(1.4)).add(right.scale(slot - 1)).add(0, 0.5 - 29 / 16.0, 0);
                Vec3 above = card.add(0, 1, 0).add(ahead.scale(0.5));
                RackAim found = RackAim.at(at, front, third, shut, above, card.subtract(above).normalize(), 5);
                helper.assertTrue(found != null && found.shelf() == 2 && found.slot() == slot, front + " card " + slot + " " + found);
                Vec3 standing = middle.add(ahead.scale(3)).add(0, 1.62 - 2.5, 0);
                float tilt = RackAim.tilt(0, 1);
                Vec3 lying = middle.add(ahead.scale(0.5 + Math.cos(tilt))).add(right.scale(slot - 1))
                        .add(0, 0.5 - 20 / 16.0 - Math.sin(tilt), 0);
                Vec3 dot = RackAim.point(at, front, 0, 1, 8 + 15 * slot, RackAim.SHELF_TOP + 0.5, 14);
                RackAim dotted = RackAim.at(at, front, top, tipped, standing, dot.subtract(standing).normalize(), 5);
                helper.assertTrue(dotted != null && dotted.shelf() == 0 && dotted.slot() == slot, front + " dot " + slot + " " + dotted);
                RackAim seen = RackAim.at(at, front, top, tipped, standing, lying.subtract(standing).normalize(), 5);
                helper.assertTrue(seen != null && seen.shelf() == 0 && seen.slot() == slot, front + " card from the ground " + slot + " " + seen);
            }
        }
        helper.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void aBalancedRackSuppliesThroughItsHatch(GameTestHelper helper) {
        Rack rack = build(helper, new BlockPos(8, 3, 8), Direction.SOUTH);
        int[] got = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(rack.machine.isFormed(), "not formed"))
                .thenExecute(() -> rack.fill(GTValues.MV, BALANCED))
                .thenExecuteFor(40, () -> {
                    rack.charge();
                    got[0] = rack.request(1000);
                })
                .thenExecute(() -> {
                    helper.assertTrue(got[0] == 128, "supplied " + got[0]);
                    helper.assertTrue(rack.machine.getOutput() == 128 && rack.machine.getCapacity() == 128, "shows " + rack.machine.getOutput());
                    helper.assertTrue(rack.machine.getStatus() == ServerRackMachine.Status.RUNNING, "" + rack.machine.getStatus());
                    rack.click(1, -1, ItemStack.EMPTY);
                })
                .thenExecuteFor(20, () -> {
                    rack.charge();
                    got[0] = rack.request(1000);
                })
                .thenExecute(() -> helper.assertTrue(got[0] == 96, "a shelf out: supplied " + got[0]))
                .thenIdle(5)
                .thenExecute(() -> helper.assertTrue(rack.machine.getOpenShelf() == 1, "shelf shut"))
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void racksSideBySideWorkAsOne(GameTestHelper helper) {
        List<Rack> row = List.of(build(helper, new BlockPos(8, 3, 8), Direction.SOUTH), build(helper, new BlockPos(11, 3, 8), Direction.SOUTH, false),
                build(helper, new BlockPos(14, 3, 8), Direction.SOUTH));
        List<Rack> others = List.of(build(helper, new BlockPos(18, 3, 8), Direction.SOUTH), build(helper, new BlockPos(14, 3, 11), Direction.NORTH));
        List<Rack> all = new ArrayList<>(row);
        all.addAll(others);
        int[] ask = { 1000 }, got = new int[1];
        helper.onEachTick(() -> {
            all.forEach(Rack::charge);
            if (row.getFirst().machine.isFormed()) {
                got[0] = row.getFirst().request(ask[0]);
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> all.forEach(rack -> helper.assertTrue(rack.machine.isFormed(), "not formed")))
                .thenExecute(() -> all.forEach(rack -> rack.fill(GTValues.MV, BALANCED)))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(row.getLast().machine.getRow().size() == 3 && others.stream().allMatch(rack -> rack.machine.getRow().size() == 1),
                            "row of " + row.getLast().machine.getRow().size());
                    helper.assertTrue(row.getFirst().machine.isLinked() && !row.get(1).machine.isLinked() && row.getLast().machine.isLinked(), "data hatches");
                    helper.assertTrue(got[0] == 3 * 128, "supplied " + got[0]);
                    HashSet<IOpticalComputationProvider> seen = new HashSet<>();
                    int twice = row.getFirst().machine.getMaxCWUt(seen) + row.getLast().machine.getMaxCWUt(seen);
                    helper.assertTrue(twice == 3 * 128, "two hatches count " + twice);
                    ask[0] = 100;
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(got[0] == 100, "asked 100, got " + got[0]);
                    int[] shares = row.stream().mapToInt(rack -> rack.machine.getOutput()).toArray();
                    helper.assertTrue(Arrays.stream(shares).sum() == 100 && Arrays.stream(shares).allMatch(share -> share >= 33), "shares " + Arrays.toString(shares));
                    helper.getLevel().removeBlock(row.get(1).machine.getBlockPos().below(), false);
                    ask[0] = 1000;
                })
                .thenIdle(20)
                .thenExecute(() -> helper.assertTrue(got[0] == 128, "row broken in the middle: " + got[0]))
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void cardsGoInAndComeBackOut(GameTestHelper helper) {
        Rack rack = build(helper, new BlockPos(8, 3, 8), Direction.EAST);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(rack.machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    ItemStack three = card(C, GTValues.HV).copyWithCount(3);
                    rack.click(2, 1, three);
                    helper.assertTrue(three.getCount() == 3, "a shut shelf took a card");
                    rack.click(2, -1, three);
                    rack.click(2, 1, three);
                    helper.assertTrue(three.getCount() == 2, "left " + three.getCount());
                    rack.click(2, 0, new ItemStack(Items.STICK));
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    RackCard shown = rack.machine.getCard(2 * RackAim.SLOTS + 1);
                    helper.assertTrue(shown != null && shown.id().equals("cpu_hv"), "shows " + shown);
                    helper.assertTrue(rack.machine.getCard(2 * RackAim.SLOTS) == null, "took a stick");
                    rack.player.getInventory().clearContent();
                    rack.click(2, 1, ItemStack.EMPTY);
                    helper.assertTrue(rack.player.getInventory().countItem(card(C, GTValues.HV).getItem()) == 1, "card not returned");
                    BlockPos inTheWay = rack.machine.getBlockPos().below().relative(Direction.EAST);
                    helper.getLevel().setBlockAndUpdate(inTheWay, Blocks.STONE.defaultBlockState());
                    rack.click(1, -1, ItemStack.EMPTY);
                    helper.assertTrue(rack.machine.getOpenShelf() == 2, "slid through stone");
                })
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void aVanillaBlastThrowsTheShelvesForward(GameTestHelper helper) {
        blast(helper, at -> helper.getLevel().explode(null, at.x, at.y, at.z, 4, Level.ExplosionInteraction.TNT));
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void aShellThrowsTheShelvesForward(GameTestHelper helper) {
        blast(helper, at -> new ExplosionAEF(helper.getLevel(), at.x, at.y, at.z, 6).makeStandard().explode());
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void withoutItsSafetyAHotRackKeepsItsPaceThenExplodes(GameTestHelper helper) {
        Rack rack = build(helper, new BlockPos(12, 3, 6), Direction.SOUTH);
        int[] got = new int[1];
        helper.onEachTick(() -> {
            if (rack.machine.isFormed() && !rack.machine.isRemoved()) {
                rack.charge();
                got[0] = rack.request(1000);
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(rack.machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    rack.fill(GTValues.MV, BALANCED);
                    rack.machine.setSafe(false);
                    set(rack.machine, "temperature", 110);
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(rack.machine.getStatus() == ServerRackMachine.Status.CRITICAL && got[0] == 128,
                            rack.machine.getStatus() + " " + got[0]);
                    set(rack.machine, "temperature", ServerRackMachine.EXPLODES + 5);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    AABB area = new AABB(rack.machine.getBlockPos()).inflate(26);
                    helper.assertTrue(rack.machine.isRemoved(), "still stands");
                    int shelves = helper.getLevel().getEntitiesOfClass(RackShelfEntity.class, area).size();
                    helper.assertTrue(shelves == RackAim.SHELVES, shelves + " shelves");
                })
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void aFlyingShelfHurtsOnceAndPushes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(12, 3, 12)));
        var victim = EntityType.IRON_GOLEM.create(level);
        victim.setNoAi(true);
        victim.moveTo(at);
        level.addFreshEntity(victim);
        float health = victim.getHealth();
        level.addFreshEntity(RackShelfEntity.of(level, at.add(0, 1, -5), Direction.SOUTH, 0, 0, new Vec3(0, 0.1, 1.15)));
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    float lost = health - victim.getHealth();
                    helper.assertTrue(lost > 7 && lost < 12, "lost " + lost);
                    victim.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void anOverheatedRackSparesItsNeighbour(GameTestHelper helper) {
        Rack rack = build(helper, new BlockPos(12, 3, 6), Direction.SOUTH), beside = build(helper, new BlockPos(9, 3, 6), Direction.SOUTH);
        AABB area = new AABB(rack.machine.getBlockPos()).inflate(26);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(rack.machine.isFormed() && beside.machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    rack.fill(GTValues.MV, BALANCED);
                    beside.fill(GTValues.MV, BALANCED);
                    rack.machine.setSafe(false);
                    set(rack.machine, "temperature", ServerRackMachine.EXPLODES + 5);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    int shelves = helper.getLevel().getEntitiesOfClass(RackShelfEntity.class, area).size();
                    helper.assertTrue(rack.machine.isRemoved() && shelves == RackAim.SHELVES, shelves + " shelves");
                    helper.assertTrue(beside.machine.isFormed() && !beside.machine.isRemoved(), "neighbour broken");
                })
                .thenWaitUntil(() -> {
                    beside.charge();
                    int got = beside.request(1000);
                    helper.assertTrue(got == 128, "neighbour supplies " + got);
                })
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void anOverheatedRackLeavesAnotherFactionsClaim(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // Controller against a chunk border, the rack astride it
        int x = 10 + Math.floorMod(15 - helper.absolutePos(new BlockPos(10, 3, 8)).getX(), 16);
        Rack rack = build(helper, new BlockPos(x, 3, 8), Direction.SOUTH);
        BlockPos middle = rack.machine.getBlockPos().below();
        List<BlockPos> claimed = new ArrayList<>(), open = new ArrayList<>();
        for (int y = -1; y <= 1; y++) {
            claimed.add(middle.offset(1, y, 1));
            open.add(middle.offset(-1, y, 1));
        }
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(rack.machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    ChunkPos own = new ChunkPos(rack.machine.getBlockPos());
                    helper.assertTrue(claimed.stream().allMatch(pos -> new ChunkPos(pos).x == own.x + 1) &&
                            open.stream().allMatch(pos -> new ChunkPos(pos).x == own.x), "not astride a border");
                    claimed.forEach(pos -> level.setBlockAndUpdate(pos, Blocks.GLASS.defaultBlockState()));
                    open.forEach(pos -> level.setBlockAndUpdate(pos, Blocks.GLASS.defaultBlockState()));
                    Runnable unclaim = claim(level, own.x + 1, own.z - 1, own.z + 1);
                    try {
                        helper.assertTrue(!WarforgeChunkUtil.canDestroyIn(null, level, claimed.getFirst()) &&
                                WarforgeChunkUtil.canDestroyIn(null, level, open.getFirst()), "claim not set up");
                        call(ServerRackMachine.class, rack.machine, "explode");
                    } finally {
                        unclaim.run();
                    }
                    helper.assertTrue(rack.machine.isRemoved(), "still stands");
                    long lost = claimed.stream().filter(pos -> !level.getBlockState(pos).is(Blocks.GLASS)).count();
                    helper.assertTrue(lost == 0, lost + " claimed blocks lost");
                    helper.assertTrue(level.getBlockState(middle.east()).is(WFBlocks.SERVER_RACK_CASING.get()), "claimed casing lost");
                    helper.assertTrue(open.stream().anyMatch(pos -> !level.getBlockState(pos).is(Blocks.GLASS)), "nothing open was broken");
                    Vec3 at = Vec3.atCenterOf(middle);
                    new ExplosionAEF(level, at.x, at.y, at.z, 5).makeStandard().explode();
                    helper.assertTrue(claimed.stream().anyMatch(pos -> !level.getBlockState(pos).is(Blocks.GLASS)), "claimed blocks were out of reach");
                })
                .thenSucceed();
    }

    /** A faction of nobody's claims column {@code x}. Returns the undoing. */
    private static Runnable claim(ServerLevel level, int x, int fromZ, int toZ) {
        try {
            var make = Faction.class.getDeclaredConstructor(UUID.class, String.class, int.class, DimBlockPos.class);
            make.setAccessible(true);
            Faction faction = make.newInstance(UUID.randomUUID(), "Strangers", 0, new DimBlockPos(level.dimension(), x * 16 + 1600, 64, 0));
            var factions = WarForgeMod.FACTIONS;
            call(FactionRegistry.class, factions.registry, "register", faction);
            List<DimBlockPos> claims = new ArrayList<>();
            for (int z = fromZ; z <= toZ; z++) {
                claims.add(new DimBlockPos(level.dimension(), x * 16, 64, z * 16));
                call(ClaimRegistry.class, factions.claims, "claim", faction, claims.getLast(), ClaimType.BASIC);
            }
            return () -> {
                claims.forEach(pos -> call(ClaimRegistry.class, factions.claims, "unclaim", faction, pos));
                call(FactionRegistry.class, factions.registry, "unregister", faction);
            };
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void call(Class<?> of, Object on, String name, Object... args) {
        try {
            var method = Arrays.stream(of.getDeclaredMethods())
                    .filter(m -> m.getName().equals(name) && m.getParameterCount() == args.length).findFirst().orElseThrow();
            method.setAccessible(true);
            method.invoke(on, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Set off behind the rack. */
    private static void blast(GameTestHelper helper, Consumer<Vec3> explosion) {
        Rack rack = build(helper, new BlockPos(12, 3, 6), Direction.SOUTH);
        AABB area = new AABB(rack.machine.getBlockPos()).inflate(26);
        ServerLevel level = helper.getLevel();
        Vec3 middle = Vec3.atCenterOf(rack.machine.getBlockPos().below());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(rack.machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    rack.fill(GTValues.MV, BALANCED);
                    explosion.accept(middle.add(0, 0, -2.5));
                    var shelves = level.getEntitiesOfClass(RackShelfEntity.class, area);
                    helper.assertTrue(shelves.size() == RackAim.SHELVES, shelves.size() + " shelves");
                    helper.assertTrue(shelves.stream().allMatch(shelf -> shelf.getDeltaMovement().z > 0.5), "not forward");
                })
                .thenWaitUntil(() -> {
                    int cards = level.getEntitiesOfClass(ItemEntity.class, area).stream().map(ItemEntity::getItem)
                            .filter(stack -> RackCard.of(stack) != null).mapToInt(ItemStack::getCount).sum();
                    helper.assertTrue(cards == RackAim.SHELVES * RackAim.SLOTS, cards + " cards spilled");
                })
                .thenExecute(() -> helper.assertTrue(level.getEntitiesOfClass(RackShelfEntity.class, area).stream()
                        .allMatch(shelf -> shelf.getZ() > middle.z + 2), "fell short"))
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void aHotRackShutsOffUntilItHasCooled(GameTestHelper helper) {
        Rack rack = build(helper, new BlockPos(8, 3, 8), Direction.NORTH);
        int[] got = new int[1];
        helper.onEachTick(() -> {
            if (rack.machine.isFormed()) {
                rack.charge();
                got[0] = rack.request(1000);
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(rack.machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    rack.fill(GTValues.MV, C, C, R, C, C, null, C, C, R, C, C, null);
                    set(rack.machine, "temperature", 90);
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertTrue(rack.machine.getStatus() == ServerRackMachine.Status.HOT, "at 90: " + rack.machine.getStatus());
                    helper.assertTrue(got[0] < 128 && got[0] > 64, "hot: supplied " + got[0]);
                    set(rack.machine, "temperature", 99.9);
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(rack.machine.getStatus() == ServerRackMachine.Status.OVERHEATED, "at 100: " + rack.machine.getStatus());
                    helper.assertTrue(got[0] == 0, "overheated: supplied " + got[0]);
                    set(rack.machine, "temperature", 61);
                })
                .thenWaitUntil(() -> helper.assertTrue(got[0] > 0, "still off"))
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void aRackWithoutPowerSaysSo(GameTestHelper helper) {
        Rack rack = build(helper, new BlockPos(8, 3, 8), Direction.WEST);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(rack.machine.isFormed(), "not formed"))
                .thenExecute(() -> rack.fill(GTValues.MV, BALANCED))
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(rack.machine.getStatus() == ServerRackMachine.Status.NO_POWER, "" + rack.machine.getStatus());
                    helper.assertTrue(rack.request(10) == 0, "computes without power");
                })
                .thenSucceed();
    }
}
