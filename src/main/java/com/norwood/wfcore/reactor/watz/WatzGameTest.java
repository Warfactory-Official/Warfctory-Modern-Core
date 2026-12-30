package com.norwood.wfcore.reactor.watz;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorFuelState;
import com.norwood.wfcore.reactor.ReactorTestRig;
import com.norwood.wfcore.reactor.SteamGrade;

import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class WatzGameTest {

    private static final String BATCH = "reactor_watz";
    private static final String ALONE = "reactor_watz_meltdown";

    /** Segments, top first. Only the lowest has more than a maintenance hatch. */
    public static List<WatzMachine> build(GameTestHelper helper, int segments, boolean pump) {
        BlockState casing = GTBlocks.CASING_TUNGSTENSTEEL_ROBUST.getDefaultState();
        BlockPos base = new BlockPos(4, 2, 4);
        int tier = GTValues.IV;
        BlockState maintenance = GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState();
        List<WatzMachine> built = new ArrayList<>();
        for (int i = 0; i < segments; i++) {
            built.addFirst(ReactorTestRig.build(helper, base.above(i * WatzMachine.HEIGHT), WatzMachine.class, WatzMachine.SLICES,
                    Map.of('S', WatzContent.WATZ.getBlock().defaultBlockState(), 'N', casing, 'C', casing, 'B', casing,
                            'E', WatzContent.ELEMENT.getDefaultState(), 'K', WatzContent.COOLER.getDefaultState()),
                    Map.of('N', i > 0 ? List.of(maintenance) : List.of(GTMachines.ITEM_IMPORT_BUS[tier].getBlock().defaultBlockState(),
                            GTMachines.ITEM_EXPORT_BUS[tier].getBlock().defaultBlockState(),
                            GTMachines.FLUID_IMPORT_HATCH[tier].getBlock().defaultBlockState(),
                            GTMachines.FLUID_EXPORT_HATCH[tier].getBlock().defaultBlockState(),
                            GTMachines.FLUID_EXPORT_HATCH[tier].getBlock().defaultBlockState(), maintenance))));
        }
        if (pump) {
            ReactorTestRig.build(helper, base.offset(WatzMachine.MID, segments * WatzMachine.HEIGHT, WatzMachine.MID),
                    WatzPumpMachine.class, WatzPumpMachine.SLICES, Map.of('S', WatzContent.PUMP.getBlock().defaultBlockState(),
                            'P', WatzContent.COOLER.getDefaultState()), Map.of());
        }
        return built;
    }

    /** Too few pellets to overheat once a test has ended. */
    private static void load(WatzMachine watz) {
        for (int i = 0; i < 4; i++) {
            watz.pellets.setStackInSlot(i, WatzContent.PELLETS.get(1).item().asStack());
        }
    }

    private static double burnup(WatzMachine watz) {
        return ReactorFuelState.of(watz.pellets.getStackInSlot(0)).burnup();
    }

    private static int tanks(WatzMachine watz, FluidStack fill, Fluid count) {
        int found = 0;
        for (MultiblockPartMachine part : watz.getParts()) {
            for (var handlers : part.getRecipeHandlers()) {
                for (Object cap : handlers.getCapability(FluidRecipeCapability.CAP)) {
                    for (var storage : ((NotifiableFluidTank) cap).getStorages()) {
                        if (fill != null && handlers.getHandlerIO() == IO.IN) storage.fill(fill, FluidAction.EXECUTE);
                        if (count != null && storage.getFluid().getFluid() == count) found += storage.getFluidAmount();
                    }
                }
            }
        }
        return found;
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void watzSegmentsRunAsOne(GameTestHelper helper) {
        List<WatzMachine> stack = build(helper, 3, true);
        WatzMachine bottom = stack.getLast();
        stack.forEach(WatzGameTest::load);
        tanks(bottom, new FluidStack(GTMaterials.DistilledWater.getFluid(), 64_000), null);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(stack.stream().allMatch(WatzMachine::isFormed), "not formed"))
                .thenIdle(40)
                .thenExecute(() -> {
                    for (WatzMachine segment : stack) helper.assertTrue(burnup(segment) > 0, "segment " + stack.indexOf(segment) + " idle");
                    helper.assertTrue(tanks(bottom, null, SteamGrade.SUPERCRITICAL.fluid()) > 0, "no steam");
                    helper.assertTrue(tanks(bottom, null, WatzContent.MUD_MATERIAL.get().getFluid()) > 0, "no mud");
                    helper.assertTrue(bottom.readout(WatzMachine.PLACE) == 1 && bottom.readout(WatzMachine.TOTAL) == 3, "miscounted");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void watzTellsEverySegmentTheStackHeat(GameTestHelper helper) {
        List<WatzMachine> stack = build(helper, 3, false);
        for (int i = 0; i < 3; i++) stack.get(i).heat = (0.2 + 0.1 * i) * WatzContent.MAX_HEAT.get();
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    int[] heats = stack.getFirst().heats();
                    helper.assertTrue(heats.length == 3 && heats[0] > heats[1] && heats[1] > heats[2],
                            "not bottom first: " + Arrays.toString(heats));
                    for (WatzMachine segment : stack) {
                        helper.assertTrue(Arrays.equals(segment.heats(), heats), "segments disagree");
                        helper.assertTrue(heats[segment.readout(WatzMachine.PLACE) - 1] == segment.readout(WatzMachine.HEAT),
                                "own heat at the wrong place");
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void watzSaysWhenNothingCoolsIt(GameTestHelper helper) {
        WatzMachine watz = build(helper, 1, true).getFirst();
        load(watz);
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> helper.assertTrue(watz.readout(WatzMachine.ALERT) == WatzMachine.NOT_COOLED, "silent"))
                .thenExecute(() -> tanks(watz, new FluidStack(GTMaterials.DistilledWater.getFluid(), 64_000), null))
                .thenIdle(30)
                .thenExecute(() -> helper.assertTrue(watz.readout(WatzMachine.ALERT) == WatzMachine.FINE, "still warns"))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void watzNeedsItsPump(GameTestHelper helper) {
        WatzMachine watz = build(helper, 1, false).getFirst();
        load(watz);
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(watz.isFormed() && burnup(watz) == 0, "runs without a pump");
                    helper.assertTrue(watz.readout(WatzMachine.ALERT) == WatzMachine.NO_PUMP, "does not say so");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void watzPumpTellsWhatStopsIt(GameTestHelper helper) {
        List<WatzMachine> stack = build(helper, 2, true);
        stack.forEach(WatzGameTest::load);
        WatzPumpMachine pump = (WatzPumpMachine) helper.getLevel().getBlockEntity(stack.getFirst().centre().above(WatzMachine.HEIGHT));
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(pump.isTurning() && pump.readout(WatzPumpMachine.SEGMENTS) == 2 && pump.readout(WatzPumpMachine.RUNS) == 1, "does not know its stack");
                    helper.assertTrue(pump.readout(WatzPumpMachine.STARVED) == 1 && pump.readout(WatzPumpMachine.HEAT) > 0, "silent about the missing water");
                    stack.getLast().hitScram();
                })
                .thenIdle(15)
                .thenExecute(() -> {
                    helper.assertTrue(!pump.isTurning() && pump.readout(WatzPumpMachine.RUNS) == 0, "turns on a stopped stack");
                    helper.getLevel().removeBlock(stack.getFirst().getBlockPos().above(), false);
                })
                .thenWaitUntil(() -> helper.assertTrue(pump.readout(WatzPumpMachine.SEGMENTS) == 0, "still shows the broken stack"))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void watzPelletsFallThroughTheStack(GameTestHelper helper) {
        List<WatzMachine> stack = build(helper, 2, false);
        load(stack.getFirst());
        stack.getFirst().pellets.setStackInSlot(4, WatzContent.DEPLETED.asStack());
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(stack.getFirst().pellets.getStackInSlot(0).isEmpty(), "hangs on top");
                    helper.assertTrue(!stack.getLast().pellets.getStackInSlot(0).isEmpty(), "not at the bottom");
                    helper.assertTrue(stack.stream().allMatch(s -> s.pellets.getStackInSlot(4).isEmpty()), "spent pellet stays");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 150)
    public static void anyWatzScramStopsTheStack(GameTestHelper helper) {
        List<WatzMachine> stack = build(helper, 2, true);
        stack.forEach(WatzGameTest::load);
        double[] before = new double[1];
        helper.startSequence()
                .thenIdle(25)
                .thenExecute(() -> {
                    helper.assertTrue(burnup(stack.getFirst()) > 0, "never ran");
                    stack.getLast().hitScram();
                    helper.assertTrue(stack.stream().noneMatch(WatzMachine::isWorkingEnabled), "not all stopped");
                })
                .thenIdle(25)
                .thenExecute(() -> before[0] = burnup(stack.getFirst()))
                .thenIdle(25)
                .thenExecute(() -> {
                    helper.assertTrue(burnup(stack.getFirst()) == before[0], "still burning");
                    stack.getFirst().hitScram();
                    helper.assertTrue(stack.stream().allMatch(WatzMachine::isWorkingEnabled), "not all started");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = ALONE, timeoutTicks = 100)
    public static void watzWithoutWaterTakesTheStackAlong(GameTestHelper helper) {
        List<WatzMachine> stack = build(helper, 2, true);
        stack.forEach(WatzGameTest::load);
        BlockPos fuel = stack.getLast().cells("E").getFirst();
        stack.getFirst().heat = 4 * WatzContent.MAX_HEAT.get();
        stack.getFirst().overheated = WatzContent.GRACE.asInt() - 2;
        helper.succeedWhen(() -> {
            helper.assertTrue(stack.stream().allMatch(WatzMachine::isRemoved), "still stands");
            helper.assertTrue(helper.getLevel().getBlockState(fuel).is(ReactorContent.CORIUM.get()), "no corium");
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void watzKeepsItsStateThroughSaving(GameTestHelper helper) {
        WatzMachine watz = build(helper, 1, false).getFirst();
        watz.heat = 1234;
        watz.mud = 56;
        watz.pellets.setStackInSlot(5, WatzContent.PELLETS.getFirst().item().asStack());
        var registries = helper.getLevel().registryAccess();
        var saved = watz.saveWithFullMetadata(registries);
        watz.heat = watz.mud = 0;
        watz.pellets.setStackInSlot(5, ItemStack.EMPTY);
        watz.loadWithComponents(saved, registries);
        helper.assertTrue(watz.heat == 1234 && watz.mud == 56, "numbers lost");
        helper.assertTrue(!watz.pellets.getStackInSlot(5).isEmpty(), "pellet lost");
        helper.succeed();
    }

    /** Settled heat of each segment as a share of the limit; the first pellets of each are {@code absorbers} boron. */
    private static double[] settle(int segments, int absorbers) {
        WatzSim[] stack = new WatzSim[segments];
        for (int s = 0; s < segments; s++) {
            stack[s] = new WatzSim();
            for (int i = 0; i < WatzSim.SLOTS; i++) {
                String kind = i < absorbers ? "boron" : "enriched_naquadah";
                var type = WatzContent.PELLETS.stream().filter(p -> p.item().getId().getPath().endsWith(kind)).findFirst().orElseThrow();
                WatzContent.describe(type.fuel(), stack[s].pellets[i]);
                stack[s].pellets[i].active = true;
            }
        }
        double[] peak = new double[segments];
        for (int tick = 0; tick < 2_000; tick++) {
            double above = 0;
            for (int s = 0; s < segments; s++) {
                double here = stack[s].flux, below = s + 1 < segments ? stack[s + 1].flux : 0;
                stack[s].heat *= 1 - WatzContent.COOLANT_DRAW.get();
                stack[s].step(true, (above + below) * WatzContent.NEIGHBOUR_FLUX.get(), WatzContent.FLUX_RATE.get());
                above = here;
                peak[s] = Math.max(peak[s], stack[s].heat / WatzContent.MAX_HEAT.get());
                stack[s].heat *= 1 - WatzContent.HEAT_LOSS.get();
            }
        }
        return peak;
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 20)
    public static void watzStackRunsHotterAndBoronCalmsIt(GameTestHelper helper) {
        double alone = settle(1, 0)[0], middle = settle(3, 0)[1], calmed = settle(3, 2)[1];
        helper.assertTrue(alone > 0.5 && alone < 0.7, "full segment at " + alone);
        helper.assertTrue(middle > alone + 0.1 && middle < 1, "middle of three at " + middle);
        helper.assertTrue(calmed < middle - 0.1, "boron leaves it at " + calmed);
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 150)
    public static void watzMudAndSteamKeepTheirHatches(GameTestHelper helper) {
        WatzMachine watz = build(helper, 1, true).getFirst();
        load(watz);
        List<IFluidHandler> outputs = new ArrayList<>();
        for (MultiblockPartMachine part : watz.getParts().stream().sorted(Comparator.comparing(MultiblockPartMachine::getBlockPos)).toList()) {
            for (var handlers : part.getRecipeHandlers()) {
                if (handlers.getHandlerIO() != IO.OUT) continue;
                for (Object cap : handlers.getCapability(FluidRecipeCapability.CAP)) outputs.addAll(List.of(((NotifiableFluidTank) cap).getStorages()));
            }
        }
        List<Set<Fluid>> seen = List.of(new HashSet<>(), new HashSet<>());
        helper.assertTrue(outputs.size() == 2, "outputs: " + outputs.size());
        helper.onEachTick(() -> {
            tanks(watz, new FluidStack(GTMaterials.DistilledWater.getFluid(), 64_000), null);
            for (int i = 0; i < 2; i++) {
                FluidStack out = outputs.get(i).drain(Integer.MAX_VALUE, FluidAction.EXECUTE);
                if (!out.isEmpty()) seen.get(i).add(out.getFluid());
            }
        });
        helper.runAfterDelay(120, () -> {
            helper.assertTrue(seen.getFirst().equals(Set.of(WatzContent.MUD_MATERIAL.get().getFluid())), "first hatch: " + seen);
            helper.assertTrue(seen.getLast().size() == 1 && !seen.getLast().equals(seen.getFirst()), "second hatch: " + seen);
            helper.succeed();
        });
    }
}
