package com.norwood.wfcore.power.engine;

import net.neoforged.neoforge.common.util.FakePlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.server.level.ServerPlayer;
import java.util.UUID;
import com.wf.wflib.probe.api.ProbeActions;
import com.mojang.authlib.GameProfile;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import net.neoforged.neoforge.items.ItemStackHandler;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.power.climate.ClimateTestBiomes;
import com.norwood.wfcore.reactor.ReactorTestRig;

import java.util.List;
import java.util.Map;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class EngineGameTest {

    private static final String BATCH = "reactor_engine";

    private static EngineMachine build(GameTestHelper helper) {
        return build(helper, 4);
    }

    private static EngineMachine build(GameTestHelper helper, int rows) {
        return build(helper, EngineSize.LARGE, rows);
    }

    private static EngineMachine build(GameTestHelper helper, EngineSize size, int rows) {
        BlockState casing = size.casing.getDefaultState();
        BlockState tank = GTMachines.FLUID_IMPORT_HATCH[GTValues.HV].getBlock().defaultBlockState();
        EngineMachine engine = ReactorTestRig.build(helper, new BlockPos(6, 3, 2), EngineMachine.class,
                size.slices(rows),
                Map.of('S', (size == EngineSize.SMALL ? EngineContent.SMALL : EngineContent.ENGINE).getBlock().defaultBlockState(), 'C', casing, 'E', casing, 'P', size.exhaust.getDefaultState()),
                Map.of('C', List.of(GTMachines.MAINTENANCE_HATCH.getBlock().defaultBlockState(), tank, tank, tank,
                        GTMachines.ENERGY_OUTPUT_HATCH[GTValues.HV].getBlock().defaultBlockState())));
        for (int i = 0; i < rows * 2; i++) {
            engine.cylinderSlots().setStackInSlot(i,
                    EngineCylinderItem.of(EngineContent.CYLINDER.get(), GTMaterials.Steel.get()));
        }
        return engine;
    }

    private static void fuel(EngineMachine engine) {
        Fluid[] fluids = { GTMaterials.Diesel.getFluid(), GTMaterials.Lubricant.getFluid(), Fluids.WATER };
        int next = 0;
        for (var part : engine.getParts()) {
            if (part instanceof FluidHatchPartMachine hatch) {
                hatch.tank.getStorages()[0].setFluid(new FluidStack(fluids[next++], 8_000));
            }
        }
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void itRunsAndMakesPower(GameTestHelper helper) {
        EngineMachine engine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(engine.isFormed(), "not formed"))
                .thenExecute(() -> fuel(engine))
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertTrue(engine.sim().eu > 0, "no power");
                    long stored = engine.getParts().stream().filter(p -> p instanceof EnergyHatchPartMachine)
                            .mapToLong(p -> ((EnergyHatchPartMachine) p).energyContainer.getEnergyStored()).sum();
                    helper.assertTrue(stored > 0, "nothing in the dynamo");
                })
                .thenExecute(() -> engine.setWorkingEnabled(false))
                .thenIdle(5)
                .thenExecute(() -> helper.assertTrue(engine.sim().eu == 0, "still firing"))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_dry", timeoutTicks = 200)
    public static void aDryTankLightsNoFuel(GameTestHelper helper) {
        EngineMachine engine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(engine.isFormed(), "not formed"))
                .thenExecute(() -> fuel(engine))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(engine.readout().fuel() != null, "burns nothing");
                    for (var part : engine.getParts()) {
                        if (part instanceof FluidHatchPartMachine hatch && hatch.tank.getStorages()[0].getFluid().is(GTMaterials.Diesel.getFluid())) {
                            hatch.tank.getStorages()[0].setFluid(FluidStack.EMPTY);
                        }
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(engine.readout().fuel() == null, "lamp still dark"))
                .thenExecute(() -> fuel(engine))
                .thenWaitUntil(() -> helper.assertTrue(engine.readout().fuel() != null && engine.sim().eu > 0, "does not come back"))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_long", timeoutTicks = 200)
    public static void aV16MakesFourTimesThePowerOfAV4(GameTestHelper helper) {
        double[] eu = new double[1];
        EngineMachine engine = build(helper, 8);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(engine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    helper.assertTrue(engine.cylinders() == 16, "cylinders " + engine.cylinders());
                    fuel(engine);
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    eu[0] = engine.sim().eu / engine.sim().rpm;
                    helper.assertTrue(engine.sim().cylinders() == 16 && eu[0] > 0, "no power");
                    for (BlockPos cell : engine.cells("ECPS")) helper.getLevel().removeBlock(cell, false);
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    EngineMachine small = build(helper, 2);
                    helper.assertTrue(small.isFormed() && small.cylinders() == 4, "small one: " + small.cylinders());
                    fuel(small);
                    helper.startSequence().thenIdle(60).thenExecute(() -> {
                        double ratio = eu[0] / (small.sim().eu / small.sim().rpm);
                        helper.assertTrue(Math.abs(ratio - 4) < 0.05, "ratio " + ratio);
                    }).thenSucceed();
                });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_small", timeoutTicks = 200)
    public static void aSmallV8MakesAQuarterOfALargeOneOnAQuarterOfTheFuel(GameTestHelper helper) {
        EngineMachine engine = build(helper, EngineSize.SMALL, 4);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(engine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    helper.assertTrue(engine.cylinders() == 8 && engine.cylinderSlots().getSlots() == 8, "cylinders " + engine.cylinders());
                    engine.setCharge(400);
                    helper.assertTrue(engine.charge() == 200, "charge " + engine.charge());
                    engine.setCharge(50);
                    fuel(engine);
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    EngineSim small = engine.sim(), large = new EngineSim(8);
                    java.util.Arrays.fill(large.fitted, true);
                    large.fuelEuPerMb = small.fuelEuPerMb;
                    large.fuelTiming = small.fuelTiming;
                    large.timing = small.timing;
                    large.efficiency = small.efficiency;
                    large.charge = 2;
                    large.bore = EngineSize.LARGE.bore();
                    large.lubricated = large.cooled = true;
                    for (int i = 0; i < 2_000; i++) large.step(new EngineSim.Rules(), true);
                    double share = small.eu / small.rpm / (large.eu / large.rpm);
                    helper.assertTrue(small.eu > 0 && Math.abs(share - 0.25) < 0.01, "share " + share);
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void aShorterEngineGivesBackWhatNoLongerFits(GameTestHelper helper) {
        EngineMachine engine = build(helper, 4);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(engine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    engine.setWorkingEnabled(false);
                    String[][] shorter = EngineSize.LARGE.slices(3);
                    BlockState casing = EngineSize.LARGE.casing.getDefaultState();
                    for (int up = 1; up < 4; up++) for (int side = 0; side < 7; side++) {
                        if (shorter[5][up].charAt(side) == 'E') helper.getLevel().setBlockAndUpdate(engine.cell(side, up, 5), casing);
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(engine.isFormed() && engine.cylinders() == 6, "still " + engine.cylinders()))
                .thenExecute(() -> {
                    helper.assertTrue(engine.cylinderSlots().getStackInSlot(6).isEmpty() && !engine.cylinderSlots().getStackInSlot(5).isEmpty(), "wrong slots");
                    int out = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(engine.getBlockPos()).inflate(4), item -> item.getItem().is(EngineContent.CYLINDER.get())).stream()
                            .mapToInt(item -> item.getItem().getCount()).sum();
                    helper.assertTrue(out == 2, out + " sets came out");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_cold", timeoutTicks = 300)
    public static void coldSiteCranksBeforeFiring(GameTestHelper helper) {
        BlockPos at = new BlockPos(8, 3, 3);
        ClimateTestBiomes.paint(helper, at, Biomes.SNOWY_PLAINS);
        EngineMachine engine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(engine.isFormed(), "not formed"))
                .thenExecute(() -> fuel(engine))
                .thenIdle(30)
                .thenExecute(() -> {
                    helper.assertTrue(engine.site() == -5, "site " + engine.site());
                    helper.assertTrue(engine.sim().rpm == 0 && engine.sim().eu == 0, "fired cold");
                })
                .thenIdle(70)
                .thenExecute(() -> {
                    helper.assertTrue(engine.sim().eu > 0, "never fired");
                    helper.assertTrue(engine.sim().efficiency <= 0.97 + 1e-9, "eff " + engine.sim().efficiency);
                    ClimateTestBiomes.paint(helper, at, Biomes.PLAINS);
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 60)
    public static void theBestTimingIsTheEnginesOwnButKnockIsNot(GameTestHelper helper) {
        EngineMachine engine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(engine.isFormed(), "not formed"))
                .thenExecute(() -> fuel(engine))
                .thenIdle(30)
                .thenExecute(() -> {
                    double off = engine.sim().fuelTiming - 16;
                    helper.assertTrue(off != 0 && Math.abs(off) <= 2.5, "best timing off by " + off);
                    helper.assertTrue(Math.abs(engine.sim().fuelTiming + engine.sim().fuelKnockMargin - 16) < 1e-9, "knock moved");
                    double[] most = new double[2];
                    for (double quirk : new double[] { -2.5, 0, 2.5 }) {
                        most[1] = 0;
                        for (int timing = 5; timing <= 25; timing++) {
                            EngineSim sim = new EngineSim(8);
                            java.util.Arrays.fill(sim.fitted, true);
                            java.util.Arrays.fill(sim.pressureLimit, 700);
                            sim.fuelEuPerMb = 480;
                            sim.fuelTiming = 16 + quirk;
                            sim.fuelKnockMargin = -quirk;
                            sim.timing = timing;
                            sim.charge = 2;
                            sim.bore = 2;
                            sim.lubricated = sim.cooled = true;
                            for (int i = 0; i < 1_000; i++) sim.step(new EngineSim.Rules(), true);
                            if (sim.knock == 0) most[1] = Math.max(most[1], sim.eu);
                        }
                        if (most[0] == 0) most[0] = most[1];
                        helper.assertTrue(Math.abs(most[1] / most[0] - 1) < 0.02, "best at " + quirk + " is " + most[1] + ", not " + most[0]);
                    }
                })
                .thenSucceed();
    }

    private static void onSite(GameTestHelper helper, ResourceKey<Biome> biome, int timing, double knockLater, double output, double air) {
        BlockPos at = new BlockPos(8, 3, 3);
        ClimateTestBiomes.paint(helper, at, biome);
        EngineMachine engine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(engine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    helper.assertTrue(engine.timing() == timing, "first timing " + engine.timing());
                    fuel(engine);
                })
                .thenWaitUntil(() -> helper.assertTrue(engine.sim().eu > 0, "never fired"))
                .thenExecute(() -> {
                    EngineSim sim = engine.sim();
                    double knock = sim.fuelTiming + sim.fuelKnockMargin - 16;
                    helper.assertTrue(Math.abs(knock - knockLater) < 1e-6, "knock later by " + knock);
                    helper.assertTrue(engine.climate[1] == Math.round(1000 * (output - 1)) && sim.efficiency <= output + 1e-9, "output " + sim.efficiency);
                    helper.assertTrue(sim.air == air && sim.knock == 0, "air " + sim.air + ", knock " + sim.knock);
                    engine.setTiming(timing + 6);
                })
                .thenWaitUntil(() -> helper.assertTrue(engine.sim().knock > 0, "never knocks"))
                .thenExecute(() -> ClimateTestBiomes.paint(helper, at, Biomes.PLAINS))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 60)
    public static void badLuckDoesNotAddToABadSite(GameTestHelper helper) {
        for (double[] at : new double[][] { { 0, 2.5, 16, 0, 2.5 }, { -2, 2.5, 16, 0, 1 }, { -2, -2.5, 16, 0, -2.5 }, { -3, 2.5, 28, -2, 0 } }) {
            boolean gasoline = at[2] == 28;
            EngineRunner runner = new EngineRunner(1);
            var slot = new net.neoforged.neoforge.items.ItemStackHandler(1);
            slot.setStackInSlot(0, EngineCylinderItem.of(EngineContent.CYLINDER.get(), GTMaterials.Steel.get()));
            runner.climate(at[0], 1, 20);
            runner.quirk(at[1]);
            Fluid fluid = gasoline ? GTMaterials.Gasoline.getFluid() : GTMaterials.Diesel.getFluid();
            var supply = new EngineRunner.Supply() {

                @Override
                public int available(Fluid wanted) {
                    return wanted == fluid ? 1_000 : 0;
                }

                @Override
                public int drain(Fluid wanted, int amount) {
                    return Math.min(amount, available(wanted));
                }
            };
            runner.tick(slot, supply, true, 10, 0.1, 1, 0, 1);
            helper.assertTrue(Math.abs(runner.sim.fuelTiming - at[2] - at[4]) < 1e-6, "best timing off by " + (runner.sim.fuelTiming - at[2]) + " with " + at[1] + " on site " + at[0]);
            helper.assertTrue(Math.abs(runner.sim.fuelTiming + runner.sim.fuelKnockMargin - at[2] - at[3] - at[0]) < 1e-6, "knock moved");
        }
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_hot", timeoutTicks = 200)
    public static void aHotSiteKnocksEarlier(GameTestHelper helper) {
        onSite(helper, Biomes.DESERT, 14, -2, 1, 55);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_humid", timeoutTicks = 200)
    public static void aHumidSiteKnocksLaterForLessPower(GameTestHelper helper) {
        onSite(helper, Biomes.SWAMP, 16, 1, 0.98, 20);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_frost", timeoutTicks = 300)
    public static void aColdSiteKnocksLaterForLessPower(GameTestHelper helper) {
        onSite(helper, Biomes.SNOWY_PLAINS, 16, 1, 0.97, 20);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 600)
    public static void earlyInjectionBlowsCylinders(GameTestHelper helper) {
        EngineMachine engine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(engine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    fuel(engine);
                    engine.setTiming(45);
                })
                .thenWaitUntil(() -> helper.assertTrue(engine.blownSlots() != 0, "nothing blew"))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void stateSurvivesSaveAndLoad(GameTestHelper helper) {
        EngineMachine engine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(engine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    engine.setTiming(22);
                    var level = helper.getLevel();
                    var loaded = (EngineMachine) BlockEntity.loadStatic(engine.getBlockPos(), engine.getBlockState(),
                            engine.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
                    helper.assertTrue(loaded.timing() == 22, "timing " + loaded.timing());
                    helper.assertTrue(EngineCylinderItem.limits(loaded.cylinderSlots().getStackInSlot(0)) != null,
                            "cylinders lost");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void thePortableEngineCharges(GameTestHelper helper) {
        BlockPos pos = new BlockPos(8, 3, 8);
        helper.setBlock(pos, EngineContent.PORTABLE_LV.getBlock().defaultBlockState());
        var engine = (PortableEngineMachine) helper.getBlockEntity(pos);
        engine.cylinderSlot().setStackInSlot(0,
                EngineCylinderItem.of(EngineContent.CYLINDER.get(), GTMaterials.Bronze.get()));
        Fluid[] fluids = { GTMaterials.Diesel.getFluid(), GTMaterials.Lubricant.getFluid() };
        for (int i = 0; i < fluids.length; i++) {
            engine.tanks().get(i).getStorages()[0].setFluid(new FluidStack(fluids[i], 4_000));
        }
        helper.startSequence()
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertTrue(engine.energyContainer.getEnergyStored() > 0, "no charge");
                    helper.assertTrue(engine.readout().cooled() && engine.readout().lubricated(), "wants water or oil");
                    ItemStack spent = engine.cylinderSlot().getStackInSlot(0).copy();
                    spent.setDamageValue(spent.getMaxDamage() - 1);
                    engine.cylinderSlot().setStackInSlot(0, spent);
                    engine.setTiming(45);
                })
                .thenWaitUntil(() -> helper.assertTrue(engine.cylinderSlot().getStackInSlot(0).isEmpty(), "outlasts its life"))
                .thenWaitUntil(() -> helper.assertTrue(engine.readout().eu() == 0, "runs without a set"))
                .thenExecute(() -> {
                    engine.setTiming(14);
                    engine.cylinderSlot().setStackInSlot(0, EngineCylinderItem.of(EngineContent.CYLINDER.get(), GTMaterials.Steel.get()));
                })
                .thenWaitUntil(() -> helper.assertTrue(engine.readout().eu() > 0, "a new set does not get it going"))
                .thenSucceed();
    }

    private static void reach(ServerPlayer player, EngineMachine engine, int slot, boolean take) {
        Vec3 stand = engine.head(slot).add(engine.outward(slot).scale(1.5));
        player.setPos(stand.x, engine.getBlockPos().getY(), stand.z);
        ProbeActions.forget(player);
        ProbeActions.perform(engine.headBlock(slot), -1, EngineControls.CYLINDER, EngineControls.arg(engine, slot, take), "", player);
    }

    private static void swapByHand(GameTestHelper helper, EngineSize size, int slot) {
        EngineMachine engine = build(helper, size, 4);
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fitter"));
        var slots = engine.cylinderSlots();
        ItemStack titanium = EngineCylinderItem.of(EngineContent.CYLINDER.get(), GTMaterials.Titanium.get());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(engine.isFormed(), "not formed"))
                .thenExecute(() -> fuel(engine))
                .thenIdle(40)
                .thenExecute(() -> {
                    player.setItemInHand(InteractionHand.MAIN_HAND, titanium.copy());
                    reach(player, engine, slot, false);
                    helper.assertTrue(player.getMainHandItem().is(titanium.getItem()) && !ItemStack.isSameItemSameComponents(slots.getStackInSlot(slot), titanium), "swapped while running");
                    engine.setWorkingEnabled(false);
                    reach(player, engine, slot, true);
                    helper.assertTrue(!slots.getStackInSlot(slot).isEmpty(), "taken out while still turning");
                })
                .thenWaitUntil(() -> helper.assertTrue(engine.stopped(), "still turning"))
                .thenExecute(() -> {
                    reach(player, engine, slot, false);
                    helper.assertTrue(ItemStack.isSameItemSameComponents(slots.getStackInSlot(slot), titanium), "not swapped");
                    helper.assertTrue(player.getInventory().countItem(titanium.getItem()) == 1, "the old set is lost");
                    player.getInventory().clearContent();
                    reach(player, engine, slot, false);
                    helper.assertTrue(!slots.getStackInSlot(slot).isEmpty(), "emptied by empty hands");
                    reach(player, engine, slot, true);
                    helper.assertTrue(slots.getStackInSlot(slot).isEmpty() && player.getInventory().countItem(titanium.getItem()) == 1, "not taken out");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 400)
    public static void handsSwapCylindersOfAStoppedEngine(GameTestHelper helper) {
        swapByHand(helper, EngineSize.LARGE, 5);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_small", timeoutTicks = 400)
    public static void handsSwapCylindersOfAStoppedSmallEngine(GameTestHelper helper) {
        swapByHand(helper, EngineSize.SMALL, 2);
    }

    /** A V2 of {@code material} on a bench, everything but {@code missing} on tap. */
    private static final class Bench implements EngineRunner.Supply {

        final EngineRunner runner = new EngineRunner(2);
        final ItemStackHandler cylinders = new ItemStackHandler(2);
        final Fluid fuel;
        final List<Fluid> missing;
        int blown;

        Bench(Material material, Fluid fuel, Fluid... missing) {
            this.fuel = fuel;
            this.missing = List.of(missing);
            for (int i = 0; i < 2; i++) cylinders.setStackInSlot(i, EngineCylinderItem.of(EngineContent.CYLINDER.get(), material));
        }

        @Override
        public int available(Fluid fluid) {
            boolean tap = fluid == fuel || fluid == GTMaterials.Lubricant.getFluid() || fluid == Fluids.WATER;
            return tap && !missing.contains(fluid) ? 1_000 : 0;
        }

        @Override
        public int drain(Fluid fluid, int amount) {
            return available(fluid) > 0 ? amount : 0;
        }

        /** Strokes of 400 EU, injected {@code early} degrees before the ideal. */
        EngineSim run(int ticks, double early) {
            for (int age = 1; age <= ticks; age++) {
                double eu = runner.sim.fuelEuPerMb == 0 ? 480 : runner.sim.fuelEuPerMb;
                blown |= runner.tick(cylinders, this, true, runner.sim.idealTiming(runner.rules()) + early, 400 / eu, 1, blown, age);
            }
            return runner.sim;
        }
    }

    private static void hears(GameTestHelper helper, Bench bench, boolean on, int ticks, String... sounds) {
        BlockPos at = helper.absolutePos(new BlockPos(4, 3, 4));
        helper.assertValueEqual(ReactorTestRig.hear(helper, at, () -> {
            for (int age = 1; age <= ticks; age++) {
                bench.runner.tick(bench.cylinders, bench, on, 16, 0.5, 1, 0, age);
                if (age % 5 == 0) bench.runner.effects(helper.getLevel(), at);
            }
        }), List.of(sounds), "sounds");
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void enginesSoundTheirStartAndStopOnce(GameTestHelper helper) {
        Bench bench = new Bench(GTMaterials.Steel.get(), GTMaterials.Diesel.getFluid());
        bench.runner.site(20);
        hears(helper, bench, false, 20);
        hears(helper, bench, true, 60, "engine_start");
        hears(helper, bench, false, 60, "engine_stop");
        Bench loaded = new Bench(GTMaterials.Steel.get(), GTMaterials.Diesel.getFluid());
        loaded.runner.sim.rpm = 400;
        hears(helper, loaded, true, 60);
        Bench frozen = new Bench(GTMaterials.Steel.get(), GTMaterials.Diesel.getFluid());
        frozen.runner.site(-30);
        frozen.runner.sim.temperature = -30;
        hears(helper, frozen, true, 15, "engine_crank");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void everySpecialCylinderHasItsTrait(GameTestHelper helper) {
        Fluid diesel = GTMaterials.Diesel.getFluid(), lube = GTMaterials.Lubricant.getFluid(), heavy = GTMaterials.HeavyFuel.getFluid();
        EngineSim steel = new Bench(GTMaterials.Steel.get(), diesel).run(800, 0);
        helper.assertTrue(!new Bench(GTMaterials.Steel.get(), diesel, Fluids.WATER).run(40, 0).cooled, "steel needs no water");
        helper.assertTrue(new Bench(GTMaterials.Aluminium.get(), diesel, Fluids.WATER).run(40, 0).cooled, "aluminium needs water");
        helper.assertTrue(!new Bench(GTMaterials.Steel.get(), diesel, lube).run(40, 0).lubricated, "steel needs no oil");
        helper.assertTrue(new Bench(GTMaterials.CobaltBrass.get(), diesel, lube).run(40, 0).lubricated, "cobalt brass needs oil");
        near(helper, "magnalium revs", new Bench(GTMaterials.Magnalium.get(), diesel).run(800, 0).eu / steel.eu, 1.3);
        EngineSim invar = new Bench(GTMaterials.Invar.get(), diesel).run(800, 0);
        near(helper, "invar thrift", invar.eu / invar.rpm / (steel.eu / steel.rpm), 1.15);
        near(helper, "steel on heavy fuel", new Bench(GTMaterials.Steel.get(), heavy).run(100, 0).wear[0], 3);
        near(helper, "ultimet on heavy fuel", new Bench(GTMaterials.Ultimet.get(), heavy).run(100, 0).wear[0], 1);
        Bench carbide = new Bench(GTMaterials.TungstenCarbide.get(), diesel), tungsten = new Bench(GTMaterials.TungstenSteel.get(), diesel);
        carbide.run(40, 6);
        helper.assertTrue(carbide.blown == 0, "a light knock broke carbide");
        carbide.run(40, 12);
        tungsten.run(40, 12);
        helper.assertTrue(carbide.blown == 3 && tungsten.blown == 0, "blown " + carbide.blown + " " + tungsten.blown);
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void fuelsKnockAndStartDifferently(GameTestHelper helper) {
        helper.assertTrue(new Bench(GTMaterials.Steel.get(), GTMaterials.Ethanol.getFluid()).run(40, 5).knock == 0, "ethanol knocks");
        near(helper, "diesel knock", new Bench(GTMaterials.Steel.get(), GTMaterials.Diesel.getFluid()).run(40, 5).knock, 0.2);
        near(helper, "gasoline knock", new Bench(GTMaterials.Steel.get(), GTMaterials.Gasoline.getFluid()).run(40, 5).knock, 0.4);
        Bench diesel = new Bench(GTMaterials.Steel.get(), GTMaterials.Diesel.getFluid()), cetane = new Bench(GTMaterials.Steel.get(), GTMaterials.CetaneBoostedDiesel.getFluid());
        diesel.runner.site(-5);
        cetane.runner.site(-5);
        helper.assertTrue(diesel.run(30, 0).eu == 0 && cetane.run(30, 0).eu > 0, "cold start");
        helper.succeed();
    }

    private static void near(GameTestHelper helper, String what, double value, double wanted) {
        helper.assertTrue(Math.abs(value / wanted - 1) < 0.03, what + ": " + value + ", not " + wanted);
    }
}
