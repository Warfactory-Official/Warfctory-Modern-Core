package com.norwood.wfcore.power.gas_turbine;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.power.climate.ClimateTestBiomes;
import com.norwood.wfcore.power.turbine.TurbineRotors;
import com.norwood.wfcore.reactor.ReactorTestRig;
import com.norwood.wfcore.reactor.SteamGrade;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class GasTurbineGameTest {

    private static final String BATCH = "power_gas_turbine";
    private static final BlockPos BASE = new BlockPos(6, 2, 3);
    private static final int BOILER_UP = 5;

    private static GasTurbineMachine build(GameTestHelper helper) {
        BlockState casing = GTBlocks.CASING_STAINLESS_TURBINE.getDefaultState();
        return ReactorTestRig.build(helper, BASE, GasTurbineMachine.class, GasTurbineSize.LARGE.slices,
                Map.of('S', GasTurbineContent.GAS_TURBINE.getBlock().defaultBlockState(), 'C', casing, 'H', casing),
                Map.of('C', List.of(GTMachines.FLUID_IMPORT_HATCH[GTValues.EV].getBlock().defaultBlockState(),
                        GTMachines.FLUID_IMPORT_HATCH[GTValues.EV].getBlock().defaultBlockState(),
                        GTMachines.ENERGY_OUTPUT_HATCH[GTValues.EV].getBlock().defaultBlockState(),
                        GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState())));
    }

    private static GasTurbineBoilerMachine boiler(GameTestHelper helper) {
        BlockState casing = GasTurbineContent.BOILER_CASING.getDefaultState();
        return ReactorTestRig.build(helper, BASE.above(BOILER_UP).east(), GasTurbineBoilerMachine.class,
                GasTurbineBoilerMachine.SLICES,
                Map.of('S', GasTurbineContent.BOILER.getBlock().defaultBlockState(), 'C', casing, 'H', casing),
                Map.of('C', List.of(GTMachines.FLUID_IMPORT_HATCH[GTValues.EV].getBlock().defaultBlockState(),
                        GTMachines.FLUID_EXPORT_HATCH[GTValues.EV].getBlock().defaultBlockState(),
                        GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState())));
    }

    private static IFluidHandler hatch(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.NORTH);
    }

    private static void supply(GameTestHelper helper, GasTurbineMachine machine) {
        for (int slot : new int[] { GasTurbineMachine.COMPRESSOR, GasTurbineMachine.TURBINE }) {
            machine.getRotors().setStackInSlot(slot, TurbineRotors.rotor(GTMaterials.Steel.get(), machine.size() == GasTurbineSize.SMALL));
        }
        hatch(helper, machine.cell(0, 0, 0)).fill(GTMaterials.Methane.getFluid(16_000), FluidAction.EXECUTE);
        hatch(helper, machine.cell(machine.size() == GasTurbineSize.SMALL ? 2 : 1, 0, 0)).fill(GTMaterials.Lubricant.getFluid(1_000), FluidAction.EXECUTE);
    }

    private static void formed(GameTestHelper helper, GasTurbineMachine machine) {
        helper.assertTrue(machine.isFormed(), "not formed");
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void gasTurbineForms(GameTestHelper helper) {
        GasTurbineMachine machine = build(helper);
        GasTurbineBoilerMachine boiler = boiler(helper);
        helper.succeedWhen(() -> {
            formed(helper, machine);
            helper.assertTrue(boiler.isFormed(), "boiler not formed");
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_cold", timeoutTicks = 100)
    public static void coldSiteRaisesGasTurbineOutput(GameTestHelper helper) {
        ClimateTestBiomes.paint(helper, BASE, Biomes.SNOWY_PLAINS);
        GasTurbineMachine machine = build(helper);
        helper.succeedWhen(() -> {
            formed(helper, machine);
            helper.assertTrue(Math.abs(machine.siteOutput() - 1.05) < 1e-6, "factor " + machine.siteOutput());
            helper.assertTrue(Arrays.equals(machine.climate, new int[] { 50, -250, 200 }), "site " + Arrays.toString(machine.climate));
            ClimateTestBiomes.paint(helper, BASE, Biomes.PLAINS);
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_hot", timeoutTicks = 100)
    public static void hotSiteBringsTheFlameCloserToTheLimit(GameTestHelper helper) {
        ClimateTestBiomes.paint(helper, BASE, Biomes.DESERT);
        GasTurbineMachine machine = build(helper);
        helper.succeedWhen(() -> {
            formed(helper, machine);
            helper.assertTrue(Arrays.equals(machine.climate, new int[] { -50, 350, 0 }), "site " + Arrays.toString(machine.climate));
            ClimateTestBiomes.paint(helper, BASE, Biomes.PLAINS);
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_humid", timeoutTicks = 100)
    public static void humidSiteStaysWithinTheCap(GameTestHelper helper) {
        ClimateTestBiomes.paint(helper, BASE, Biomes.JUNGLE);
        GasTurbineMachine machine = build(helper);
        helper.succeedWhen(() -> {
            formed(helper, machine);
            helper.assertTrue(machine.climate[0] >= -50 && machine.climate[0] < -40 && machine.climate[1] == -150, "site " + Arrays.toString(machine.climate));
            ClimateTestBiomes.paint(helper, BASE, Biomes.PLAINS);
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void plainsGasTurbineKeepsItsOutput(GameTestHelper helper) {
        GasTurbineMachine machine = build(helper);
        helper.succeedWhen(() -> {
            formed(helper, machine);
            helper.assertTrue(Math.abs(machine.siteOutput() - 0.984) < 1e-6, "factor " + machine.siteOutput());
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_run", timeoutTicks = 600)
    public static void gasTurbineMakesPowerAndSteam(GameTestHelper helper) {
        double startup = GasTurbineContent.STARTUP.get();
        GasTurbineContent.TUNING.set("startup_ticks", 60);
        GasTurbineMachine machine = build(helper);
        GasTurbineBoilerMachine boiler = boiler(helper);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    formed(helper, machine);
                    helper.assertTrue(boiler.isFormed(), "boiler not formed");
                })
                .thenExecute(() -> {
                    supply(helper, machine);
                    machine.adjustThrottle(70);
                    hatch(helper, boiler.cell(0, 0, 0))
                            .fill(GTMaterials.DistilledWater.getFluid(16_000), FluidAction.EXECUTE);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(machine.getOutput() > 500, "output " + machine.getOutput() + " " +
                            machine.getPhase());
                    FluidStack steam = hatch(helper, boiler.cell(2, 0, 0)).getFluidInTank(0);
                    helper.assertTrue(steam.getFluid() == SteamGrade.HIGH_PRESSURE.fluid(), "no steam");
                })
                .thenExecute(() -> {
                    GasTurbineContent.TUNING.set("startup_ticks", startup);
                    machine.setWorkingEnabled(false);
                })
                .thenIdle(15)
                .thenExecute(() -> helper.assertTrue(machine.getPhase() == GasTurbineSim.Phase.STOPPING,
                        "still " + machine.getPhase()))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void gasTurbineKeepsStateOverReload(GameTestHelper helper) {
        GasTurbineMachine machine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> {
                    supply(helper, machine);
                    machine.adjustThrottle(40);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    var registries = helper.getLevel().registryAccess();
                    CompoundTag saved = machine.saveWithFullMetadata(registries);
                    machine.adjustThrottle(-40);
                    machine.getRotors().setStackInSlot(0, ItemStack.EMPTY);
                    machine.loadWithComponents(saved, registries);
                    helper.assertTrue(machine.getThrottle() == 40, "throttle " + machine.getThrottle());
                    helper.assertTrue(machine.getPhase() == GasTurbineSim.Phase.STARTING, "phase");
                    helper.assertTrue(!machine.getRotors().getStackInSlot(0).isEmpty(), "rotor lost");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_fail", timeoutTicks = 600)
    public static void gasTurbineOverheatThrowsBlades(GameTestHelper helper) {
        double startup = GasTurbineContent.STARTUP.get(), stress = GasTurbineContent.STRESS_TICKS.get(),
                power = GasTurbineContent.BURST_POWER.get(), heating = GasTurbineContent.TEMP_RATE.get(),
                spool = GasTurbineContent.SPOOL.get();
        GasTurbineContent.TUNING.set("startup_ticks", 60);
        GasTurbineContent.TUNING.set("ticks_to_failure_100_degrees_over", 20);
        GasTurbineContent.TUNING.set("failure_explosion_power", 0);
        GasTurbineContent.TUNING.set("temperature_per_tick", 10);
        GasTurbineContent.TUNING.set("throttle_percent_per_tick", 5);
        GasTurbineMachine machine = build(helper);
        BlockPos controller = machine.getBlockPos();
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> {
                    supply(helper, machine);
                    machine.adjustThrottle(120);
                })
                .thenWaitUntil(() -> helper.assertTrue(helper.getLevel().getBlockState(controller).isAir(),
                        "stress " + machine.getStress()))
                .thenExecute(() -> {
                    GasTurbineContent.TUNING.set("startup_ticks", startup);
                    GasTurbineContent.TUNING.set("ticks_to_failure_100_degrees_over", stress);
                    GasTurbineContent.TUNING.set("failure_explosion_power", power);
                    GasTurbineContent.TUNING.set("temperature_per_tick", heating);
                    GasTurbineContent.TUNING.set("throttle_percent_per_tick", spool);
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_small", timeoutTicks = 600)
    public static void smallGasTurbineMakesPower(GameTestHelper helper) {
        double startup = GasTurbineContent.STARTUP.get();
        GasTurbineContent.TUNING.set("startup_ticks", 60);
        BlockState casing = GTBlocks.CASING_STEEL_SOLID.getDefaultState();
        GasTurbineMachine machine = ReactorTestRig.build(helper, BASE, GasTurbineMachine.class, GasTurbineSize.SMALL.slices,
                Map.of('S', GasTurbineContent.SMALL.getBlock().defaultBlockState(), 'C', casing, 'H', casing),
                Map.of('C', List.of(GTMachines.FLUID_IMPORT_HATCH[GTValues.MV].getBlock().defaultBlockState(),
                        GTMachines.FLUID_IMPORT_HATCH[GTValues.MV].getBlock().defaultBlockState(),
                        GTMachines.ENERGY_OUTPUT_HATCH[GTValues.MV].getBlock().defaultBlockState(),
                        GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState())));
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> {
                    supply(helper, machine);
                    machine.adjustThrottle(70);
                })
                .thenWaitUntil(() -> helper.assertTrue(machine.getOutput() > 60, "output " + machine.getOutput() + " " + machine.getPhase()))
                .thenExecute(() -> GasTurbineContent.TUNING.set("startup_ticks", startup))
                .thenSucceed();
    }
}
