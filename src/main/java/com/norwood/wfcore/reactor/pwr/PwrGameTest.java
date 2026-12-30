package com.norwood.wfcore.reactor.pwr;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.multiblock.error.PatternStringError;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTMachines;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorTestRig;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class PwrGameTest {

    private static final String BATCH = "reactor_pwr";
    private static final BlockPos BASE = new BlockPos(2, 2, 2);

    record Core(GameTestHelper helper, PwrMachine reactor, BlockPos items, BlockPos water, BlockPos steam) {

        void load(int rods) {
            load("heu235", rods);
        }

        void load(String fuel, int rods) {
            var bus = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, items, Direction.NORTH);
            var rod = PwrContent.TUNING.fuels().stream().filter(f -> f.item.getPath().endsWith("_" + fuel))
                    .findFirst().orElseThrow();
            for (int i = 0; i < rods; i++) {
                ItemStack stack = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(rod.item));
                if (!ItemHandlerHelper.insertItem(bus, stack, false).isEmpty()) {
                    helper.fail("input bus refused fuel");
                }
            }
        }

        /** As the bus has room. */
        void feed(String fuel, int rods) {
            var bus = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, items, Direction.NORTH);
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(WFCore.id("pwr_rod_" + fuel));
            int[] left = { rods };
            helper.onEachTick(() -> {
                while (left[0] > 0 && ItemHandlerHelper.insertItem(bus, new ItemStack(item), false).isEmpty()) left[0]--;
            });
        }

        void addWater() {
            tank(water).fill(new FluidStack(Fluids.WATER, 8_000), IFluidHandler.FluidAction.EXECUTE);
        }

        int steamMade() {
            return tank(steam).getFluidInTank(0).getAmount();
        }

        /** Shares of the limits; what the core holds stays loaded. */
        void heat(double core, double hull, double flux) {
            var registries = helper.getLevel().registryAccess();
            CompoundTag saved = reactor.saveWithFullMetadata(registries);
            helper.assertTrue(saved.contains("coreHeat") && saved.contains("hullHeat"), "heat not saved");
            saved.putDouble("coreHeat", core * reactor.coreCapacity());
            saved.putDouble("hullHeat", hull * reactor.hullCapacity());
            saved.putDouble("flux", flux);
            saved.putDouble("rodLevel", reactor.rodTarget());
            reactor.loadWithComponents(saved, registries);
        }

        void cool() {
            addWater();
            tank(steam).drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.EXECUTE);
        }

        private IFluidHandler tank(BlockPos pos) {
            return helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.NORTH);
        }
    }

    private static final String[] ROWS = { "FRFRFRF", "XXXXXXX", "NNNNNNN", "XXXXXQ " };
    private static final String[] GAP = { "       ", "XXXXX  ", "NNNNN  ", "       " };

    private static Core build(GameTestHelper helper, String[][] layers) {
        return build(helper, BASE, PwrShape.EXAMPLE, (x, y, z) -> z < layers.length && y < layers[z].length ? layers[z][y].charAt(x) : ' ');
    }

    interface Filling {

        /** From the front's clockwise side, the floor and the front. */
        char at(int x, int y, int z);
    }

    static String[][] slices(PwrShape shape, Filling filling) {
        String[][] slices = shape.slices();
        for (int z = 0; z < shape.insideDeep(); z++) {
            for (int y = 0; y < shape.insideTall(); y++) {
                StringBuilder row = new StringBuilder(slices[z + 1][y + 1]);
                for (int x = 0; x < shape.insideWide(); x++) row.setCharAt(x + 1, filling.at(x, y, z));
                slices[z + 1][y + 1] = row.toString();
            }
        }
        return slices;
    }

    static Core build(GameTestHelper helper, BlockPos base, PwrShape shape, Filling filling) {
        PwrMachine reactor = place(helper, base, slices(shape, filling), shape.equals(PwrShape.EXAMPLE) ? GTValues.LV : GTValues.IV);
        helper.assertTrue(reactor.isFormed(), "reactor did not form");
        helper.assertTrue(reactor.shape().equals(shape), "formed as " + reactor.shape());
        return new Core(helper, reactor, reactor.cell(0, 0, 0), reactor.cell(2, 0, 0), reactor.cell(3, 0, 0));
    }

    static PwrMachine place(GameTestHelper helper, BlockPos base, String[][] slices, int tier) {
        Map<Character, BlockState> palette = new HashMap<>();
        palette.put('C', PwrContent.CASING.getDefaultState());
        palette.put('T', PwrContent.CASING.getDefaultState());
        palette.put('B', PwrContent.CASING.getDefaultState());
        palette.put('G', GTBlocks.CASING_LAMINATED_GLASS.getDefaultState());
        palette.put('S', PwrContent.PWR.get().defaultBlockState());
        palette.put('F', PwrContent.FUEL_CHANNEL.getDefaultState());
        palette.put('R', PwrContent.CONTROL_CHANNEL.getDefaultState());
        palette.put('N', PwrContent.COOLANT_CHANNEL.getDefaultState());
        palette.put('X', PwrContent.HEAT_EXCHANGER.getDefaultState());
        palette.put('Q', PwrContent.NEUTRON_SOURCE.getDefaultState());
        palette.put('H', PwrContent.HEAT_SINK.getDefaultState());
        palette.put('P', PwrContent.REFLECTOR.getDefaultState());
        List<BlockState> hatches = List.of(
                GTMachines.ITEM_IMPORT_BUS[GTValues.IV].getBlock().defaultBlockState(),
                GTMachines.ITEM_EXPORT_BUS[GTValues.LV].getBlock().defaultBlockState(),
                GTMachines.FLUID_IMPORT_HATCH[tier].getBlock().defaultBlockState(),
                GTMachines.FLUID_EXPORT_HATCH[tier].getBlock().defaultBlockState(),
                GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState());
        return ReactorTestRig.build(helper, base, PwrMachine.class, slices, palette, Map.of('C', hatches));
    }

    /** One block of cells repeated through the core, a source in its middle. */
    private static Filling repeated(PwrShape shape, String cells, int wide, int tall) {
        int deep = cells.length() / wide / tall;
        return (x, y, z) -> x == shape.insideWide() / 2 && y == shape.insideTall() / 2 && z == shape.insideDeep() / 2 ? 'Q' :
                cells.charAt(x % wide + wide * (y % tall) + wide * tall * (z % deep));
    }

    private static final BlockPos CORNER = new BlockPos(2, 1, 0);
    private static final PwrShape SMALLEST = new PwrShape(5, 5, 5, 2), LARGEST = new PwrShape(16, 16, 16, 8), FLAT = new PwrShape(16, 5, 9, 7),
            TOWER = new PwrShape(6, 14, 8, 2);
    private static final String LARGE_CELLS = "NNNXNNNNNNNNNNPNNNNNNNNNRHNPNF";

    /** Settles near its balance on medium enriched uranium and is shut down again. */
    private static void runs(GameTestHelper helper, PwrShape shape, Filling filling, double core, double hull, double flux, double least, double most) {
        Core plant = build(helper, CORNER, shape, filling);
        int rods = plant.reactor.layout().rods();
        plant.feed("meu", rods);
        plant.reactor.setRodTarget(0);
        plant.heat(core, hull, flux);
        helper.onEachTick(plant::cool);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(plant.reactor.loadedRods() == rods, plant.reactor.loadedRods() + " of " + rods + " rods loaded"))
                .thenIdle(1_000)
                .thenExecute(() -> {
                    double steam = plant.reactor.steamEuPerTick(), danger = plant.reactor.dangerFraction();
                    WFCore.LOGGER.info("PWR {}: {} EU/t, heat {}, {} rods", shape, steam, danger, rods);
                    helper.assertTrue(steam > least && steam < most && danger > 0.4 && danger < 0.6, "steam " + steam + ", heat " + danger);
                    plant.reactor.setWorkingEnabled(false);
                })
                .thenIdle(200)
                .thenExecute(() -> {
                    helper.assertTrue(plant.reactor.heatPerTick() < 1, "SCRAM leaves " + plant.reactor.heatPerTick());
                    plant.reactor.eject();
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 1_500)
    public static void smallestRuns(GameTestHelper helper) {
        runs(helper, SMALLEST, repeated(SMALLEST, "FRPNHXNNPFFHFNFNFNFHFRFF", 4, 3), 0.49, 0.3, 20_000, 1_400, 1_900);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 1_500)
    public static void largestRuns(GameTestHelper helper) {
        runs(helper, LARGEST, repeated(LARGEST, LARGE_CELLS, 5, 3), 0.5, 0.28, 1_300_000, 60_000, 70_000);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 1_500)
    public static void lopsidedRuns(GameTestHelper helper) {
        runs(helper, FLAT, repeated(FLAT, "NNNPXFNHNPHFFNPNNNNHPNRXNNH", 3, 3), 0.5, 0.47, 450_000, 20_000, 25_000);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void rebuiltInAnotherSize(GameTestHelper helper) {
        Filling core = (x, y, z) -> y > 0 ? 'N' : x == 0 ? 'F' : x == 1 ? 'R' : 'Q';
        build(helper, CORNER, SMALLEST, core);
        build(helper, CORNER, TOWER, core);
        PwrShape other = new PwrShape(6, 14, 8, 3);
        Core right = build(helper, new BlockPos(20, 1, 0), other, core);
        helper.assertTrue(right.reactor.controls(1, 0) && right.reactor.controls(1, 5) && !right.reactor.controls(0, 5) && !right.reactor.controls(3, 5), "control columns");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void refusesWrongShapes(GameTestHelper helper) {
        Filling core = (x, y, z) -> 'N';
        refuse(helper, 2, new PwrShape(4, 5, 5, 1), "small");
        refuse(helper, 10, new PwrShape(7, 5, 5, 2), "middle");
        refuse(helper, 20, new PwrShape(17, 5, 5, 8), "open");
        String[][] wall = slices(SMALLEST, core);
        wall[1][1] = "CCCCC";
        refuse(helper, 40, wall, "controller");
        String[][] holed = slices(SMALLEST, core);
        holed[2][4] = "TT TT";
        PwrMachine reactor = place(helper, new BlockPos(48, 1, 0), holed, GTValues.LV);
        helper.assertTrue(!reactor.isFormed(), "formed with a hole in the roof");
        BlockPos hole = helper.absolutePos(new BlockPos(50, 5, 2));
        helper.getLevel().setBlockAndUpdate(hole, PwrContent.CASING.getDefaultState());
        helper.succeedWhen(() -> helper.assertTrue(reactor.isFormed(), "the mended roof did not form it"));
    }

    private static void refuse(GameTestHelper helper, int x, PwrShape shape, String reason) {
        refuse(helper, x, slices(shape, (a, b, c) -> 'N'), reason);
    }

    private static void refuse(GameTestHelper helper, int x, String[][] slices, String reason) {
        PwrMachine reactor = place(helper, new BlockPos(x, 1, 0), slices, GTValues.LV);
        String said = reactor.getDefaultPatternState().getErrors().stream()
                .map(error -> error instanceof PatternStringError text ? text.component.toString() : error.toString()).toList().toString();
        helper.assertTrue(!reactor.isFormed(), "formed: " + reason);
        helper.assertTrue(said.contains("wfcore.reactor.pwr.refused." + reason), "expected " + reason + ", said " + said);
    }

    /** Rods, heat and size of the largest; then a save from when there was one size only. */
    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void largestAndOldSavesLoad(GameTestHelper helper) {
        Core plant = build(helper, CORNER, LARGEST, (x, y, z) -> x == 0 && y == 0 && z == 0 ? 'Q' : y == 0 && x % 2 == 1 ? 'R' : 'F');
        int rods = plant.reactor.layout().rods();
        plant.feed("meu", 64);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(plant.reactor.loadedRods() == 64, "rods not loaded"))
                .thenExecute(() -> {
                    var registries = helper.getLevel().registryAccess();
                    CompoundTag saved = plant.reactor.saveWithFullMetadata(registries);
                    CompoundTag storage = storage(saved);
                    var items = storage.getList("Items", 10);
                    items.getCompound(items.size() - 1).putInt("Slot", rods - 1);
                    PwrMachine copy = load(plant, saved, registries);
                    helper.assertTrue(copy.shape().equals(LARGEST), "size lost: " + copy.shape());
                    helper.assertTrue(copy.cell(15, 15, 15).equals(plant.reactor.cell(15, 15, 15)), "cells lost");
                    String again = copy.saveWithFullMetadata(registries).toString();
                    helper.assertTrue(again.contains("Slot:" + (rods - 1)), "last rod lost of " + rods);

                    saved.remove("size");
                    storage.putInt("Size", 175);
                    items.getCompound(items.size() - 1).putInt("Slot", 174);
                    PwrMachine old = load(plant, saved, registries);
                    helper.assertTrue(old.shape().equals(PwrShape.EXAMPLE), "old save became " + old.shape());
                    CompoundTag loaded = storage(old.saveWithFullMetadata(registries));
                    helper.assertTrue(loaded.getList("Items", 10).size() == 64 && loaded.toString().contains("Slot:174"), "old save lost rods");
                    helper.assertTrue(loaded.getInt("Size") > 175, "old save keeps " + loaded.getInt("Size") + " slots");
                    plant.reactor.eject();
                })
                .thenSucceed();
    }

    private static PwrMachine load(Core plant, CompoundTag saved, net.minecraft.core.HolderLookup.Provider registries) {
        PwrMachine copy = (PwrMachine) BlockEntity.loadStatic(plant.reactor.getBlockPos(), plant.reactor.getBlockState(), saved, registries);
        copy.setLevel(plant.helper.getLevel());
        copy.follow();
        return copy;
    }

    /** The rods' inventory: the longest. */
    private static CompoundTag storage(CompoundTag tag) {
        CompoundTag best = tag.contains("Items") && tag.contains("Size") ? tag : null;
        for (String key : tag.getAllKeys()) {
            if (!(tag.get(key) instanceof CompoundTag inner)) continue;
            CompoundTag found = storage(inner);
            if (found != null && (best == null || found.getInt("Size") > best.getInt("Size"))) best = found;
        }
        return best;
    }

    /** Budgets are ten times what a desktop needs. */
    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void largestIsCheap(GameTestHelper helper) {
        Core plant = build(helper, CORNER, LARGEST, repeated(LARGEST, LARGE_CELLS, 5, 3));
        plant.feed("meu", plant.reactor.layout().rods());
        plant.reactor.setRodTarget(50);
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(plant.reactor.loadedRods() == plant.reactor.layout().rods(), "rods not loaded");
            int ticks = 4_000;
            long spent = 0;
            for (int i = 0; i < 2 * ticks; i++) {
                plant.cool();
                long from = System.nanoTime();
                plant.reactor.tickReactor(helper.getLevel());
                if (i >= ticks) spent += System.nanoTime() - from;
            }
            double tick = spent / 1e3 / ticks;
            helper.assertTrue(plant.reactor.isFormed() && plant.reactor.steamEuPerTick() > 10_000, "not running");
            long from = System.nanoTime();
            for (int i = 0; i < 10; i++) plant.reactor.formStructure(plant.reactor.DEFAULT_STRUCTURE);
            double form = (System.nanoTime() - from) / 1e7;
            WFCore.LOGGER.info("PWR {}: tick {} us, forming {} ms", LARGEST, tick, form);
            plant.reactor.setWorkingEnabled(false);
            plant.reactor.eject();
            helper.assertTrue(tick < 200, "tick takes " + tick + " us");
            helper.succeed();
        });
    }

    private static Core running(GameTestHelper helper) {
        Core core = build(helper, new String[][] { ROWS, GAP, ROWS, GAP, ROWS });
        core.load(12);
        core.reactor.setRodTarget(0);
        return core;
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 20)
    public static void forms(GameTestHelper helper) {
        build(helper, new String[][] { ROWS, GAP, ROWS, GAP, ROWS });
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 400)
    public static void runsMakesSteamAndScrams(GameTestHelper helper) {
        Core core = running(helper);
        helper.onEachTick(core::addWater);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(core.steamMade() > 0, "no steam"))
                .thenExecute(() -> core.reactor.setWorkingEnabled(false))
                .thenIdle(150)
                .thenExecute(() -> {
                    helper.assertTrue(core.reactor.rodLevel() == 100, "rods not in");
                    helper.assertTrue(core.reactor.heatPerTick() == 0, "still reacting");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void stateSurvivesReload(GameTestHelper helper) {
        Core core = running(helper);
        helper.runAfterDelay(50, () -> {
            var registries = helper.getLevel().registryAccess();
            double heat = core.reactor.coreHeat(), rods = core.reactor.rodLevel();
            CompoundTag saved = core.reactor.saveWithFullMetadata(registries);
            core.reactor.setRodTarget(100);
            core.reactor.eject();
            core.reactor.loadWithComponents(saved, registries);
            helper.assertTrue(heat > 0 && core.reactor.coreHeat() == heat, "heat lost");
            helper.assertTrue(core.reactor.rodLevel() == rods, "rod position lost");
            helper.assertTrue(saved.toString().contains("pwr_rod_heu235"), "fuel lost");
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_melt", timeoutTicks = 600)
    public static void uncooledCoreMeltsDown(GameTestHelper helper) {
        double blast = PwrContent.BLAST.get(), release = PwrContent.RELEASE.get();
        PwrContent.TUNING.set("meltdown_blast", 1);
        PwrContent.TUNING.set("meltdown_release_rad", 1);
        String[] compact = { "FFF", "FFF", "FFF" };
        String[] layer = new String[3];
        for (int i = 0; i < 3; i++) layer[i] = "  " + compact[i] + "  ";
        String[] control = { "  R    ", "  Q    " };
        Core core = build(helper, new String[][] { layer, control });
        core.load(9);
        core.reactor.setRodTarget(0);
        core.heat(0.99, 0.99, 0);
        BlockPos fuel = core.reactor.cell(3, 1, 1);
        helper.succeedWhen(() -> {
            helper.assertTrue(helper.getLevel().getBlockState(fuel).is(ReactorContent.CORIUM.get()), "no corium yet");
            PwrContent.TUNING.set("meltdown_blast", blast);
            PwrContent.TUNING.set("meltdown_release_rad", release);
            for (BlockPos pos : BlockPos.withinManhattan(fuel, 4, 4, 4)) {
                if (helper.getLevel().getBlockState(pos).is(ReactorContent.CORIUM.get())) helper.getLevel().removeBlock(pos, false);
            }
        });
    }

    private static final String[] OUTER = { "NNHRHNN", "NNHNHNN", "NNNXNNN", "NNNHNNN", "NNXXXNN" };
    private static final String[] INNER = { "FFNFNFF", "FHHNHHF", "FNXRXNF", "XNNNNNX", "FNFFFNF" };
    private static final String[] MIDDLE = { "XFHFHFX", "HNFRFNH", "NHNQNHN", "NRNXNRN", "RNFFFNR" };

    /** The showcase core at full power, warm: heat as it settles with every rod out. */
    static Core fullPower(GameTestHelper helper, String fuel, int rodsIn) {
        Core core = build(helper, new String[][] { OUTER, INNER, MIDDLE, INNER, OUTER });
        core.load(fuel, 36);
        core.reactor.setRodTarget(rodsIn);
        return core;
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 1_500)
    public static void uraniumCoreGivesPowerAndStops(GameTestHelper helper) {
        Core core = fullPower(helper, "meu", 0);
        core.heat(0.5, 0.46, 200_000);
        helper.onEachTick(core::cool);
        helper.startSequence()
                .thenIdle(1_000)
                .thenExecute(() -> {
                    double steam = core.reactor.steamEuPerTick(), danger = core.reactor.dangerFraction();
                    helper.assertTrue(steam > 13_000 && steam < 15_000 && danger > 0.4 && danger < 0.6, "steam " + steam + ", heat " + danger);
                    core.reactor.setWorkingEnabled(false);
                })
                .thenIdle(200)
                .thenExecute(() -> helper.assertTrue(core.reactor.heatPerTick() < 1, "SCRAM leaves " + core.reactor.heatPerTick()))
                .thenSucceed();
    }

    /** No water from the start. {@code late}: ticks between the alarm and the SCRAM, below 0 = nobody comes. */
    private static void loseWater(GameTestHelper helper, String fuel, int rodsIn, double core, double hull, int late) {
        Core plant = fullPower(helper, fuel, rodsIn);
        plant.heat(core, hull, 200_000);
        double warning = PwrContent.WARNING_AT.get();
        int[] since = { -1 };
        double[] worst = { 0 };
        helper.onEachTick(() -> {
            double danger = plant.reactor.dangerFraction();
            worst[0] = Math.max(worst[0], danger);
            if (since[0] < 0 && danger < warning) return;
            since[0]++;
            if (since[0] == late) plant.reactor.setWorkingEnabled(false);
            if (late < 0 && danger > 0.98) {
                plant.reactor.setWorkingEnabled(false);
                plant.reactor.eject();
                plant.heat(0, 0, 0);
                helper.assertTrue(since[0] >= 400, "only " + since[0] + " ticks from alarm to meltdown");
                helper.succeed();
            }
            if (late >= 0 && since[0] == late + 1_200) {
                helper.assertTrue(plant.reactor.isFormed() && danger < warning, "still at " + danger + ", worst " + worst[0]);
                plant.reactor.eject();
                helper.succeed();
            }
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 3_000)
    public static void waterLossLeavesTimeToAct(GameTestHelper helper) {
        loseWater(helper, "meu", 0, 0.5, 0.46, -1);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 3_000)
    public static void strongFuelLeavesTimeToAct(GameTestHelper helper) {
        loseWater(helper, "heu235", 30, 0.69, 0.63, -1);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 3_000)
    public static void scramTenSecondsLateSavesIt(GameTestHelper helper) {
        loseWater(helper, "meu", 0, 0.5, 0.46, 200);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 3_000)
    public static void scramTenSecondsLateSavesStrongFuel(GameTestHelper helper) {
        loseWater(helper, "heu235", 30, 0.69, 0.63, 200);
    }
}
