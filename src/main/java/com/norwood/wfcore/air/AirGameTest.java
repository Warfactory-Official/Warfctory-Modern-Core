package com.norwood.wfcore.air;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.power.turbine.TurbineRotors;
import com.norwood.wfcore.reactor.ReactorTestRig;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.norwood.wfcore.air.AirCollectorMachine.*;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class AirGameTest {

    private static final BlockPos BASE = new BlockPos(2, 2, 6);

    private static AirCollectorMachine build(GameTestHelper helper, int tanks, int tier, boolean fans, AtomicBoolean on) {
        List<BlockState> hatches = new ArrayList<>(List.of(GTMachines.ENERGY_INPUT_HATCH[tier].getBlock().defaultBlockState(), GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock().defaultBlockState(),
                GTMachines.ITEM_EXPORT_BUS[GTValues.LV].getBlock().defaultBlockState(), GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState()));
        for (int i = 0; i < tanks; i++) hatches.add(GTMachines.FLUID_EXPORT_HATCH[GTValues.HV].getBlock().defaultBlockState());
        BlockState cold = GTBlocks.CASING_ALUMINIUM_FROSTPROOF.get().defaultBlockState();
        AirCollectorMachine air = ReactorTestRig.build(helper, BASE, AirCollectorMachine.class, AirShape.SLICES,
                Map.of('S', AirContent.COLLECTOR.getBlock().defaultBlockState(), 'C', cold, 'A', cold, 'N', GTBlocks.CASING_STAINLESS_CLEAN.get().defaultBlockState(),
                        'P', GTBlocks.CASING_STEEL_PIPE.get().defaultBlockState(), 'B', GTBlocks.LIGHT_CONCRETE.get().defaultBlockState()),
                Map.of('C', hatches));
        helper.assertTrue(air.isFormed(), "not formed: " + ReactorTestRig.faults(air));
        if (fans) for (int i = 0; i < FANS; i++) air.rotors.setStackInSlot(i, TurbineRotors.rotor(GTMaterials.Steel.get(), true));
        helper.onEachTick(() -> air.getParts().forEach(part -> {
            if (part instanceof EnergyHatchPartMachine hatch) hatch.energyContainer.setEnergyStored(on.get() ? hatch.energyContainer.getEnergyCapacity() : 0);
        }));
        return air;
    }

    private static void filters(AirCollectorMachine air) {
        for (int i = 0; i < FILTERS; i++) air.filters.setStackInSlot(i, AirContent.FILTER.asStack());
    }

    private static int gas(AirCollectorMachine air, String name) {
        int sum = 0;
        for (var part : air.getParts()) {
            if (!(part instanceof FluidHatchPartMachine hatch)) continue;
            for (var tank : hatch.tank.getStorages()) if (tank.getFluid().is(BuiltInRegistries.FLUID.get(GTCEu.id(name)))) sum += tank.getFluidAmount();
        }
        return sum;
    }

    private static ItemBusPartMachine bus(AirCollectorMachine air, IO way) {
        return air.getParts().stream().filter(part -> part instanceof ItemBusPartMachine bus && bus.getInventory().getHandlerIO().support(way)).map(ItemBusPartMachine.class::cast).findFirst().orElseThrow();
    }

    private static String seen(AirCollectorMachine air) {
        return "state " + air.readout(STATE) + ", cold " + air.readout(COLD) + ", flow " + air.readout(FLOW) + ", power " + air.readout(POWER) + ", site " + air.readout(SITE) + ", gases " + air.products();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "air_collector", timeoutTicks = 200)
    public static void theCutDecidesTheGases(GameTestHelper helper) {
        AirCollectorMachine air = build(helper, 8, GTValues.EV, true, new AtomicBoolean(true));
        filters(air);
        air.chill();
        int[] nitrogen = new int[2];
        helper.runAfterDelay(80, () -> {
            nitrogen[0] = gas(air, "nitrogen");
            helper.assertTrue(nitrogen[0] > 0 && gas(air, "oxygen") > 0 && gas(air, "argon") == 0 && gas(air, "xenon") == 0, "cut 1: " + seen(air));
            air.setCut(AirMix.CUTS);
        });
        helper.runAfterDelay(160, () -> {
            nitrogen[1] = gas(air, "nitrogen") - nitrogen[0];
            helper.assertTrue(gas(air, "argon") > 0 && gas(air, "xenon") > 0 && gas(air, "krypton") > 0 && nitrogen[1] < nitrogen[0], "cut 4: " + seen(air));
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "air_collector", timeoutTicks = 200)
    public static void nothingComesOutWarm(GameTestHelper helper) {
        AirCollectorMachine air = build(helper, 3, GTValues.EV, true, new AtomicBoolean(true));
        filters(air);
        helper.runAfterDelay(150, () -> {
            helper.assertTrue(air.readout(STATE) == COOLING && air.readout(FLOW) > 0 && gas(air, "nitrogen") == 0, seen(air));
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "air_collector", timeoutTicks = 200)
    public static void aFullTankBlocksOnlyItsGas(GameTestHelper helper) {
        AirCollectorMachine air = build(helper, 2, GTValues.EV, true, new AtomicBoolean(true));
        filters(air);
        air.chill();
        var first = air.getParts().stream().filter(part -> part instanceof FluidHatchPartMachine).map(FluidHatchPartMachine.class::cast).findFirst().orElseThrow().tank.getStorages()[0];
        first.setFluid(new FluidStack(BuiltInRegistries.FLUID.get(GTCEu.id("nitrogen")), first.getCapacity()));
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(gas(air, "nitrogen") == first.getCapacity() && gas(air, "oxygen") > 0 && air.readout(VENTED) == 1, seen(air));
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "air_collector", timeoutTicks = 200)
    public static void cloggedFiltersAreReplacedFromTheBus(GameTestHelper helper) {
        AirCollectorMachine air = build(helper, 2, GTValues.EV, true, new AtomicBoolean(true));
        filters(air);
        ItemStack nearly = AirContent.FILTER.asStack();
        nearly.setDamageValue(nearly.getMaxDamage() - 1);
        air.filters.setStackInSlot(0, nearly);
        air.chill();
        helper.runAfterDelay(120, () -> {
            helper.assertTrue(air.dirt(0) == 100, "not clogged: " + air.dirt(0) + ", " + seen(air));
            bus(air, IO.IN).getInventory().setStackInSlot(0, AirContent.FILTER.asStack());
        });
        helper.runAfterDelay(170, () -> {
            helper.assertTrue(air.dirt(0) < 5 && bus(air, IO.OUT).getInventory().getStackInSlot(0).is(AirContent.CLOGGED.get()), "dirt " + air.dirt(0));
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "air_collector", timeoutTicks = 200)
    public static void gritWearsTheFans(GameTestHelper helper) {
        AirCollectorMachine air = build(helper, 2, GTValues.EV, true, new AtomicBoolean(true));
        for (int i = 0; i < DRAWERS; i++) air.filters.setStackInSlot(i, AirContent.FILTER.asStack());
        air.chill();
        helper.runAfterDelay(190, () -> {
            int clean = air.rotors.getStackInSlot(0).getDamageValue(), bare = air.rotors.getStackInSlot(1).getDamageValue();
            helper.assertTrue(bare > 3 * Math.max(1, clean), "clean " + clean + ", bare " + bare);
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "air_collector", timeoutTicks = 200)
    public static void smallHatchesOnlySlowItDown(GameTestHelper helper) {
        AirCollectorMachine air = build(helper, 2, GTValues.LV, true, new AtomicBoolean(true));
        filters(air);
        air.chill();
        helper.runAfterDelay(100, () -> {
            long limit = 2 * GTValues.V[GTValues.LV];
            helper.assertTrue(air.readout(STATE) == WORKING && air.readout(POWER) > 0 && air.readout(POWER) <= limit && gas(air, "nitrogen") > 0, seen(air));
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "air_collector", timeoutTicks = 250)
    public static void itStopsWithoutPowerFansOrOpenAir(GameTestHelper helper) {
        AtomicBoolean on = new AtomicBoolean(true);
        AirCollectorMachine air = build(helper, 2, GTValues.EV, false, on);
        filters(air);
        air.chill();
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(air.readout(STATE) == NO_FANS && air.rotorsFree(), seen(air));
            for (int i = 0; i < FANS; i++) air.rotors.setStackInSlot(i, TurbineRotors.rotor(GTMaterials.Steel.get(), true));
        });
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(air.readout(STATE) == WORKING && !air.rotorsFree(), seen(air));
            on.set(false);
        });
        helper.runAfterDelay(150, () -> {
            helper.assertTrue(air.readout(STATE) == NO_POWER && air.warms(), seen(air));
            on.set(true);
            for (int fan = 0; fan < FANS; fan++) helper.getLevel().setBlockAndUpdate(BlockPos.containing(air.rotorAt(fan)).north(AirShape.WALL), Blocks.STONE.defaultBlockState());
        });
        helper.runAfterDelay(200, () -> {
            helper.assertTrue(air.readout(STATE) == BLOCKED, seen(air));
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "air_collector", timeoutTicks = 100)
    public static void coldFiltersAndFansSurviveAReload(GameTestHelper helper) {
        AirCollectorMachine air = build(helper, 2, GTValues.EV, true, new AtomicBoolean(true));
        filters(air);
        air.chill();
        air.setCut(3);
        helper.runAfterDelay(30, () -> {
            var level = helper.getLevel();
            var saved = air.saveWithFullMetadata(level.registryAccess());
            for (int i = 0; i < FILTERS; i++) air.filters.setStackInSlot(i, ItemStack.EMPTY);
            air.rotors.setStackInSlot(1, ItemStack.EMPTY);
            air.setCut(1);
            air.loadWithComponents(saved, level.registryAccess());
            helper.assertTrue(air.cut() == 3 && !air.filters.getStackInSlot(11).isEmpty() && !air.rotors.getStackInSlot(1).isEmpty(), "lost: cut " + air.cut());
            helper.succeed();
        });
    }
}
