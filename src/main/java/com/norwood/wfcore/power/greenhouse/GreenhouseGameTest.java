package com.norwood.wfcore.power.greenhouse;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.power.heat.FirePitMachine;
import com.norwood.wfcore.power.heat.HeatBed;
import com.norwood.wfcore.power.heat.HeatContent;
import com.norwood.wfcore.reactor.ReactorTestRig;

import java.util.List;
import java.util.Map;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class GreenhouseGameTest {

    private static final BlockPos BASE = new BlockPos(8, 2, 8);

    private static GreenhouseMachine tower(GameTestHelper helper, boolean water) {
        BlockState casing = GTBlocks.CASING_STEEL_SOLID.get().defaultBlockState();
        GreenhouseMachine tower = ReactorTestRig.build(helper, BASE, GreenhouseMachine.class, GreenhouseShape.SLICES,
                Map.of('S', GreenhouseContent.TOWER.getBlock().defaultBlockState(), 'B', GTBlocks.LIGHT_CONCRETE.get().defaultBlockState(), 'C', casing, 'R', casing, 'G', Blocks.GLASS.defaultBlockState()),
                Map.of('C', List.of(GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock().defaultBlockState(), GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock().defaultBlockState(),
                        GTMachines.ITEM_EXPORT_BUS[GTValues.LV].getBlock().defaultBlockState(), GTMachines.FLUID_IMPORT_HATCH[GTValues.LV].getBlock().defaultBlockState(),
                        GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState())));
        helper.assertTrue(tower.isFormed(), "not formed");
        helper.onEachTick(() -> tower.getParts().forEach(part -> {
            if (part instanceof EnergyHatchPartMachine hatch) hatch.energyContainer.setEnergyStored(hatch.energyContainer.getEnergyCapacity());
            if (water && part instanceof FluidHatchPartMachine hatch) hatch.tank.setFluidInTank(0, new FluidStack(Fluids.WATER, 4_000));
        }));
        return tower;
    }

    private static ItemBusPartMachine bus(GreenhouseMachine tower, IO way) {
        return tower.getParts().stream().filter(part -> part instanceof ItemBusPartMachine bus && bus.getInventory().getHandlerIO().support(way)).map(ItemBusPartMachine.class::cast).findFirst().orElseThrow();
    }

    private static int made(GreenhouseMachine tower, Item item) {
        var out = bus(tower, IO.OUT).getInventory();
        int count = 0;
        for (int i = 0; i < out.getSlots(); i++) if (out.getStackInSlot(i).is(item)) count += out.getStackInSlot(i).getCount();
        return count;
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "greenhouse", timeoutTicks = 200)
    public static void ripeCropIsHarvestedAndTheSameKindWearsTheSoil(GameTestHelper helper) {
        GreenhouseMachine tower = tower(helper, true);
        tower.seeds.storage.setStackInSlot(0, new ItemStack(Items.WHEAT_SEEDS));
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(tower.readout(GreenhouseMachine.STATE) == GreenhouseMachine.GROWING && tower.grown(0) > 0, "state " + tower.readout(GreenhouseMachine.STATE) + ", grown " + tower.grown(0));
            tower.ripen(0);
        });
        helper.runAfterDelay(70, () -> {
            helper.assertTrue(made(tower, Items.WHEAT) == 4, "wheat " + made(tower, Items.WHEAT));
            helper.assertTrue(tower.soil(0) == 1 && tower.grown(0) < 0.1F, "soil " + tower.soil(0) + ", grown " + tower.grown(0));
            tower.ripen(0);
        });
        helper.runAfterDelay(95, () -> {
            helper.assertTrue(made(tower, Items.WHEAT) == 8 && tower.soil(0) < 0.9F, "wheat " + made(tower, Items.WHEAT) + ", soil " + tower.soil(0));
            bus(tower, IO.IN).getInventory().setStackInSlot(0, new ItemStack(Items.CARROT));
        });
        helper.runAfterDelay(120, () -> {
            helper.assertTrue(tower.crop(1) == Items.CARROT, "tray 1 holds " + tower.crop(1));
            for (int tray = 2; tray < GreenhouseMachine.TRAYS; tray++) tower.seeds.storage.setStackInSlot(tray, new ItemStack(Items.WHEAT_SEEDS));
            bus(tower, IO.IN).getInventory().setStackInSlot(0, new ItemStack(Items.POTATO));
            tower.ripen(0);
        });
        helper.runAfterDelay(145, () -> {
            helper.assertTrue(tower.crop(0) == Items.POTATO && made(tower, Items.WHEAT_SEEDS) == 1, "tray 0 holds " + tower.crop(0));
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "greenhouse", timeoutTicks = 200)
    public static void withoutWaterNothingGrows(GameTestHelper helper) {
        GreenhouseMachine tower = tower(helper, false);
        tower.seeds.storage.setStackInSlot(3, new ItemStack(Items.OAK_SAPLING));
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(tower.readout(GreenhouseMachine.STATE) == GreenhouseMachine.DRY && tower.grown(3) == 0, "state " + tower.readout(GreenhouseMachine.STATE));
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "greenhouse_night", timeoutTicks = 200)
    public static void lowVoltagePowerCarriesTheLampsAtNight(GameTestHelper helper) {
        helper.setDayTime(18_000);
        GreenhouseMachine tower = tower(helper, true);
        tower.seeds.storage.setStackInSlot(0, new ItemStack(Items.WHEAT_SEEDS));
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(tower.readout(GreenhouseMachine.LAMPS) == 100, "lamps " + tower.readout(GreenhouseMachine.LAMPS));
            helper.assertTrue(tower.readout(GreenhouseMachine.STATE) == GreenhouseMachine.GROWING && tower.grown(0) > 0, "state " + tower.readout(GreenhouseMachine.STATE));
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "greenhouse_exhaust", timeoutTicks = 500)
    public static void exhaustOfALitFirePitFeedsTheCrops(GameTestHelper helper) {
        GreenhouseMachine tower = tower(helper, true);
        tower.seeds.storage.setStackInSlot(0, new ItemStack(Items.WHEAT_SEEDS));
        HeatBed kind = HeatBed.BRICK;
        BlockState casing = kind.casing.get().defaultBlockState();
        FirePitMachine pit = ReactorTestRig.build(helper, BASE.offset(-5, 0, 0), FirePitMachine.class, kind.slices,
                Map.of('S', HeatContent.BEDS.get(kind).getBlock().defaultBlockState(), 'C', casing, 'B', casing, 'F', kind.glowing.get().defaultBlockState(), 'K', kind.core.get().defaultBlockState()), Map.of());
        helper.assertTrue(pit.isFormed(), "pit not formed");
        pit.setLevelSetting(6);
        helper.runAfterDelay(130, () -> {
            helper.assertTrue(tower.readout(GreenhouseMachine.STATE) == GreenhouseMachine.GROWING && tower.readout(GreenhouseMachine.AIR) == 0, "cold pit burning " + pit.isBurning() + ", state " + tower.readout(GreenhouseMachine.STATE) + ", air " + tower.readout(GreenhouseMachine.AIR) + ", warmth " + tower.readout(GreenhouseMachine.WARMTH));
            pit.fuels.setStackInSlot(0, new ItemStack(Items.COAL_BLOCK, 64));
        });
        helper.runAfterDelay(140, () -> helper.succeedWhen(() -> helper.assertTrue(tower.readout(GreenhouseMachine.AIR) == 1, "air " + tower.readout(GreenhouseMachine.AIR) + ", pit burning " + pit.isBurning())));
    }
}
