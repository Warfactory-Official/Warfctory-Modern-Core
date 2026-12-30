package com.norwood.wfcore.power.rtg;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.machines.GTMultiMachines;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.common.machine.DepositBlockEntity;
import com.norwood.wfcore.common.machine.DrillRigMachine;
import com.norwood.wfcore.common.machine.DrillRigStructure;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.wf.wflib.recon.api.ReconTargets;
import com.wf.wflib.recon.api.TargetSnapshot;

import java.util.function.BiFunction;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class RtgGameTest {

    private static final String ARENA = "powerline_arena_wide", BATCH = "rtg";
    private static final Direction FRONT = Direction.SOUTH;

    private static BlockState facing(Block block, Direction front) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, front) :
                state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
    }

    private static RtgHatchMachine hatch(ServerLevel level, BlockPos pos) {
        return (RtgHatchMachine) MetaMachine.getMachine(level, pos);
    }

    private static RtgHatchMachine place(GameTestHelper helper, BlockPos pos, boolean hv) {
        ServerLevel level = helper.getLevel();
        level.setBlockAndUpdate(pos, facing((hv ? RtgContent.HV_HATCH : RtgContent.MV_HATCH).getBlock(), FRONT));
        return hatch(level, pos);
    }

    private static void load(RtgHatchMachine hatch, ItemEntry<RtgPelletItem> pellet, int count) {
        for (int slot = 0; slot < count; slot++) {
            hatch.pellets.storage.setStackInSlot(slot, pellet.asStack());
        }
    }

    private static TargetSnapshot contact(ServerLevel level, BlockPos pos) {
        return ReconTargets.collect(level, new AABB(pos).inflate(2)).stream()
                .filter(target -> target.sourceId() == RtgSignatures.id(pos)).findFirst().orElse(null);
    }

    @GameTest(template = ARENA, batch = BATCH, timeoutTicks = 100)
    public static void aHatchGivesWhatItsPelletsMake(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(4, 4, 4)), big = at.east(3), hot = at.east(6);
        RtgHatchMachine one = place(helper, at, false), hv = place(helper, big, true), over = place(helper, hot, false);
        load(one, RtgContent.PLUTONIUM_PELLET, 1);
        load(hv, RtgContent.PLUTONIUM_PELLET, RtgContent.HV_SLOTS);
        load(over, RtgContent.POLONIUM_PELLET, RtgContent.MV_SLOTS);
        helper.assertValueEqual(one.getOutput(), 32, "one pellet");
        helper.assertValueEqual(hv.getOutput(), 512, "full HV");
        helper.assertValueEqual(over.getOutput(), 128, "one amp at most");
        helper.assertValueEqual(one.slots(), RtgContent.MV_SLOTS, "MV slots");
        helper.assertTrue(GTCapabilityHelper.getEnergyContainer(level, at, FRONT) == null, "a cable can tap the hatch");
        long before = one.energyContainer.getEnergyStored();
        helper.runAfterDelay(20, () -> {
            helper.assertValueEqual(one.energyContainer.getEnergyStored() - before, 640L, "twenty ticks of one pellet");
            helper.assertValueEqual(hv.energyContainer.getEnergyStored(), hv.energyContainer.getEnergyCapacity(), "buffer");
            helper.succeed();
        });
    }

    @GameTest(template = ARENA, batch = BATCH, timeoutTicks = 500)
    public static void pelletsDecayAndAreLeftSpent(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(4, 4, 4));
        RtgHatchMachine hatch = place(helper, at, false);
        ItemStack old = RtgContent.STRONTIUM_PELLET.asStack();
        old.set(RtgContent.USED_TICKS, (int) RtgPelletItem.life(old) - 150);
        hatch.pellets.storage.setStackInSlot(0, old);
        hatch.pellets.storage.setStackInSlot(1, RtgContent.PLUTONIUM_PELLET.asStack());
        helper.assertValueEqual(hatch.getOutput(), 42, "a worn and a fresh pellet");
        helper.succeedWhen(() -> {
            helper.assertTrue(hatch.pellets.storage.getStackInSlot(0).is(RtgContent.SPENT_PELLET.get()), "not spent yet");
            ItemStack fresh = hatch.pellets.storage.getStackInSlot(1);
            helper.assertTrue(RtgPelletItem.used(fresh) >= 200, "no decay on the fresh one");
            helper.assertValueEqual(hatch.getOutput(), 31, "power of the pellet left");
        });
    }

    @GameTest(template = ARENA, batch = BATCH, timeoutTicks = 100)
    public static void automationTakesOnlySpentPellets(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(4, 4, 4));
        place(helper, at, false);
        var items = GTCapabilityHelper.getItemHandler(helper.getLevel(), at, FRONT);
        helper.assertTrue(items.insertItem(0, RtgContent.PLUTONIUM_PELLET.asStack(), false).isEmpty(), "pellet refused");
        helper.assertTrue(items.insertItem(1, new ItemStack(Items.IRON_INGOT), false).getCount() == 1, "iron taken");
        helper.assertTrue(items.extractItem(0, 1, false).isEmpty(), "a live pellet came out");
        hatch(helper.getLevel(), at).pellets.storage.setStackInSlot(2, RtgContent.SPENT_PELLET.asStack());
        helper.assertTrue(items.extractItem(2, 1, false).is(RtgContent.SPENT_PELLET.get()), "spent pellet stuck");
        helper.succeed();
    }

    @GameTest(template = ARENA, batch = BATCH, timeoutTicks = 200)
    public static void aHatchKeepsItsPelletsThroughASave(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(4, 4, 4));
        ItemStack worn = RtgContent.PLUTONIUM_PELLET.asStack();
        worn.set(RtgContent.USED_TICKS, 123_456);
        place(helper, at, false).pellets.storage.setStackInSlot(2, worn);
        CompoundTag saved = level.getBlockEntity(at).saveWithFullMetadata(level.registryAccess());
        BlockState state = level.getBlockState(at);
        hatch(level, at).pellets.storage.setStackInSlot(2, ItemStack.EMPTY);
        level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(at, state);
        level.getBlockEntity(at).loadWithComponents(saved, level.registryAccess());
        ItemStack loaded = hatch(level, at).pellets.storage.getStackInSlot(2);
        helper.assertTrue(loaded.is(RtgContent.PLUTONIUM_PELLET.get()), "pellet lost: " + loaded);
        helper.assertValueEqual(RtgPelletItem.used(loaded), 123_456, "decay");
        helper.succeed();
    }

    @GameTest(template = ARENA, batch = BATCH, timeoutTicks = 100)
    public static void thermalSensorsSeeALoadedHatch(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(4, 4, 4));
        RtgHatchMachine hatch = place(helper, at, false);
        helper.assertTrue(contact(level, at) == null, "an empty hatch is warm");
        load(hatch, RtgContent.PLUTONIUM_PELLET, RtgContent.MV_SLOTS);
        TargetSnapshot full = contact(level, at);
        helper.assertTrue(full != null && Math.abs(full.signature().thermal() - 128 * 0.004) < 1e-4, "signature of " + full);
        level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        helper.assertTrue(contact(level, at) == null, "a removed hatch is still warm");
        helper.succeed();
    }

    /** Builds a multiblock of {@code slices} run front, up, right; {@code cells} gets the symbol and its index among equals. */
    private static MultiblockControllerMachine build(ServerLevel level, BlockPos controller, MultiblockMachineDefinition definition,
                                                     String[][] slices, BiFunction<Character, Integer, BlockState> cells) {
        Direction deep = RelativeDirection.FRONT.getRelativeFacing(FRONT, Direction.UP),
                right = RelativeDirection.RIGHT.getRelativeFacing(FRONT, Direction.UP);
        int cs = 0, cy = 0, cx = 0;
        for (int s = 0; s < slices.length; s++) {
            for (int y = 0; y < slices[s].length; y++) {
                if (slices[s][y].indexOf('S') >= 0) {
                    cs = s;
                    cy = y;
                    cx = slices[s][y].indexOf('S');
                }
            }
        }
        int[] seen = new int[128];
        for (int s = 0; s < slices.length; s++) {
            for (int y = 0; y < slices[s].length; y++) {
                for (int x = 0; x < slices[s][y].length(); x++) {
                    char symbol = slices[s][y].charAt(x);
                    BlockState state = symbol == 'S' ? facing(definition.getBlock(), FRONT) : cells.apply(symbol, seen[symbol]++);
                    if (state != null) level.setBlockAndUpdate(controller.relative(deep, s - cs).above(y - cy).relative(right, x - cx), state);
                }
            }
        }
        return (MultiblockControllerMachine) MetaMachine.getMachine(level, controller);
    }

    private static final String[][] FLUID_RIG = {
            { "XXX", "#F#", "#F#", "#F#", "###", "###", "###" },
            { "XXX", "FCF", "FCF", "FCF", "#F#", "#F#", "#F#" },
            { "XSX", "#F#", "#F#", "#F#", "###", "###", "###" } };

    /** @param hatches RTG hatches in the base */
    private static MultiblockControllerMachine fluidRig(ServerLevel level, BlockPos controller, int hatches) {
        return build(level, controller, GTMultiMachines.FLUID_DRILLING_RIG[GTValues.MV].get(), FLUID_RIG, (symbol, i) -> switch (symbol) {
            case 'X' -> i < hatches ? facing(RtgContent.MV_HATCH.getBlock(), FRONT) :
                    i == 6 ? facing(GTMachines.FLUID_EXPORT_HATCH[GTValues.MV].getBlock(), FRONT) : GTBlocks.CASING_STEEL_SOLID.getDefaultState();
            case 'C' -> GTBlocks.CASING_STEEL_SOLID.getDefaultState();
            case 'F' -> BuiltInRegistries.BLOCK.get(com.gregtechceu.gtceu.GTCEu.id("steel_frame")).defaultBlockState();
            default -> null;
        });
    }

    private static BlockPos find(ServerLevel level, BlockPos around, Block block) {
        return BlockPos.betweenClosedStream(around.offset(-5, -1, -5), around.offset(5, 8, 5))
                .filter(pos -> level.getBlockState(pos).is(block)).map(BlockPos::immutable).findFirst().orElseThrow();
    }

    @GameTest(template = ARENA, batch = BATCH, timeoutTicks = 800)
    public static void aFluidRigRunsOnAnRtgHatchAlone(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos controller = helper.absolutePos(new BlockPos(8, 40, 8));
        MultiblockControllerMachine rig = fluidRig(level, controller, 1);
        load(hatch(level, find(level, controller, RtgContent.MV_HATCH.getBlock())), RtgContent.PLUTONIUM_PELLET, RtgContent.MV_SLOTS);
        BlockPos out = find(level, controller, GTMachines.FLUID_EXPORT_HATCH[GTValues.MV].getBlock());
        helper.succeedWhen(() -> {
            helper.assertTrue(rig.isFormed(), "not formed");
            var tank = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, out, FRONT);
            helper.assertTrue(!tank.getFluidInTank(0).isEmpty(), "nothing pumped");
        });
    }

    @GameTest(template = ARENA, batch = BATCH, timeoutTicks = 200)
    public static void aSecondRtgHatchIsRefused(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MultiblockControllerMachine one = fluidRig(level, helper.absolutePos(new BlockPos(8, 40, 8)), 1),
                two = fluidRig(level, helper.absolutePos(new BlockPos(8, 60, 8)), 2);
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(one.isFormed(), "one hatch not formed");
            helper.assertTrue(!two.isFormed(), "two hatches formed");
            helper.succeed();
        });
    }

    /** A vacuum freezer with {@code power} as its energy supply. */
    private static MultiblockControllerMachine freezer(ServerLevel level, BlockPos controller, Block power) {
        String[][] slices = { { "XXX", "XXX", "XXX" }, { "XXX", "X#X", "XXX" }, { "XXX", "XSX", "XXX" } };
        return build(level, controller, GTMultiMachines.VACUUM_FREEZER.get(), slices, (symbol, i) -> switch (symbol) {
            case 'X' -> i == 0 ? facing(power, FRONT) :
                    i == 1 ? facing(GTMachines.MAINTENANCE_HATCH.getBlock(), FRONT) : GTBlocks.CASING_ALUMINIUM_FROSTPROOF.getDefaultState();
            default -> Blocks.AIR.defaultBlockState();
        });
    }

    @GameTest(template = ARENA, batch = BATCH, timeoutTicks = 200)
    public static void otherMachinesRefuseTheHatch(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MultiblockControllerMachine wired = freezer(level, helper.absolutePos(new BlockPos(6, 20, 8)), GTMachines.ENERGY_INPUT_HATCH[GTValues.MV].getBlock()),
                rtg = freezer(level, helper.absolutePos(new BlockPos(6, 40, 8)), RtgContent.MV_HATCH.getBlock());
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(wired.isFormed(), "the freezer itself is built wrong");
            helper.assertTrue(!rtg.isFormed(), "a freezer took an RTG hatch");
            helper.succeed();
        });
    }

    private static BlockPos cell(BlockPos controller, int side, int y, int x) {
        return controller.relative(FRONT, x - 7).above(y - 4).relative(FRONT.getClockWise(), side - 8);
    }

    @GameTest(template = ARENA, batch = BATCH, timeoutTicks = 800)
    public static void theDrillingRigRunsOnAnRtgHatchAlone(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos controller = helper.absolutePos(new BlockPos(8, 40, 8));
        String[][] aisles = DrillRigStructure.AISLES;
        for (int side = 0; side < aisles.length; side++) {
            for (int y = 0; y < aisles[side].length; y++) {
                for (int x = 0; x < aisles[side][y].length(); x++) {
                    BlockState state = switch (aisles[side][y].charAt(x)) {
                        case 'A' -> GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        case 'B' -> x == 13 && y == 3 && side == 4 ? facing(RtgContent.MV_HATCH.getBlock(), FRONT) :
                                x == 13 && y == 3 && side == 5 ? facing(GTMachines.ITEM_EXPORT_BUS[GTValues.LV].getBlock(), FRONT) :
                                        BuiltInRegistries.BLOCK.get(com.gregtechceu.gtceu.GTCEu.id("steel_frame")).defaultBlockState();
                        case 'C' -> GTBlocks.CASING_STEEL_GEARBOX.getDefaultState();
                        case 'D' -> GTBlocks.LIGHT_CONCRETE.getDefaultState();
                        case 'E' -> GTBlocks.CASING_STEEL_PIPE.getDefaultState();
                        case 'F' -> WFBlocks.DRILL_HEAD.getDefaultState();
                        case 'G' -> GTBlocks.CASING_GRATE.getDefaultState();
                        case 'M' -> facing(GTMachines.MUFFLER_HATCH[GTValues.LV].getBlock(), Direction.UP);
                        case 'S' -> facing(WFMachines.DRILL_RIG.getBlock(), FRONT);
                        default -> null;
                    };
                    if (state != null) level.setBlockAndUpdate(cell(controller, side, y, x), state);
                }
            }
        }
        DrillRigMachine rig = (DrillRigMachine) MetaMachine.getMachine(level, controller);
        load(hatch(level, cell(controller, 4, 3, 13)), RtgContent.PLUTONIUM_PELLET, 2);
        BlockPos ore = rig.getDrillHeadWorldPos().below(), bus = cell(controller, 5, 3, 13);
        level.setBlockAndUpdate(ore, WFBlocks.DEPOSIT.get().defaultBlockState());
        ((DepositBlockEntity) level.getBlockEntity(ore)).init(WFCore.id("iron_deposit"), 100);
        helper.succeedWhen(() -> {
            helper.assertTrue(rig.isFormed(), "not formed");
            var raw = GTCapabilityHelper.getItemHandler(level, bus, FRONT).getStackInSlot(0);
            helper.assertTrue(raw.is(Items.RAW_IRON), raw + " on the bus");
        });
    }
}
