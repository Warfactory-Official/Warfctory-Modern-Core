package com.norwood.wfcore.glyphid;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorTestRig;
import com.wf.wflib.colony.api.Colonies;
import com.wf.wflib.colony.api.Colony;
import com.wf.wflib.colony.api.EntityGlyphid;
import com.wf.wflib.colony.api.GlyphidEggs;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class GlyphidGameTest {

    private static final BlockPos BASE = new BlockPos(8, 2, 3);

    private static List<BlockState> hatches() {
        return List.of(GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock().defaultBlockState(), GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock().defaultBlockState(),
                GTMachines.ITEM_EXPORT_BUS[GTValues.LV].getBlock().defaultBlockState(), GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState());
    }

    private static void power(GameTestHelper helper, MultiblockControllerMachine machine, AtomicBoolean on) {
        helper.onEachTick(() -> machine.getParts().forEach(part -> {
            if (part instanceof EnergyHatchPartMachine hatch) hatch.energyContainer.setEnergyStored(on.get() ? hatch.energyContainer.getEnergyCapacity() : 0);
        }));
    }

    private static FarmMachine farm(GameTestHelper helper, AtomicBoolean on) {
        FarmMachine farm = unpowered(helper);
        power(helper, farm, on);
        return farm;
    }

    private static FarmMachine unpowered(GameTestHelper helper) {
        BlockState casing = GlyphidContent.CASING.get().defaultBlockState();
        FarmMachine farm = ReactorTestRig.build(helper, BASE, FarmMachine.class, FarmShape.SLICES,
                Map.of('S', GlyphidContent.FARM.getBlock().defaultBlockState(), 'C', casing, 'N', casing, 'G', GTBlocks.CASING_GRATE.get().defaultBlockState(), 'X', GTBlocks.CASING_STEEL_GEARBOX.get().defaultBlockState()),
                Map.of('C', hatches()));
        helper.assertTrue(farm.isFormed(), "not formed: " + ReactorTestRig.faults(farm));
        return farm;
    }

    private static IncubatorMachine incubator(GameTestHelper helper, int pods, AtomicBoolean on) {
        BlockState casing = GlyphidContent.CASING.get().defaultBlockState();
        IncubatorMachine row = ReactorTestRig.build(helper, BASE, IncubatorMachine.class, IncubatorShape.slices(pods),
                Map.of('S', GlyphidContent.INCUBATOR.getBlock().defaultBlockState(), 'C', casing, 'N', casing, 'G', GTBlocks.CASING_GRATE.get().defaultBlockState()),
                Map.of('C', hatches()));
        helper.assertTrue(row.isFormed() && row.pods() == pods, "formed " + row.isFormed() + ", pods " + row.pods());
        power(helper, row, on);
        return row;
    }

    private static void put(MultiblockControllerMachine machine, int slot, ItemStack stack) {
        bus(machine, IO.IN).getInventory().setStackInSlot(slot, stack);
    }

    private static ItemBusPartMachine bus(MultiblockControllerMachine machine, IO way) {
        return machine.getParts().stream().filter(part -> part instanceof ItemBusPartMachine bus && bus.getInventory().getHandlerIO().support(way)).map(ItemBusPartMachine.class::cast).findFirst().orElseThrow();
    }

    private static int made(MultiblockControllerMachine machine, Predicate<ItemStack> what) {
        var out = bus(machine, IO.OUT).getInventory();
        int count = 0;
        for (int i = 0; i < out.getSlots(); i++) if (what.test(out.getStackInSlot(i))) count += out.getStackInSlot(i).getCount();
        return count;
    }

    private static ItemStack egg(GameTestHelper helper, String caste, int count) {
        return GlyphidEggs.warm(Broods.caste(caste), false, helper.getLevel().getGameTime()).copyWithCount(count);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "glyphid_farm", timeoutTicks = 200)
    public static void feedDecidesWhatTheQueenLays(GameTestHelper helper) {
        FarmMachine farm = farm(helper, new AtomicBoolean(true));
        put(farm, 0, egg(helper, "grunt", 1));
        helper.runAfterDelay(30, () -> {
            helper.assertFalse(farm.hasQueen(), "a common egg became a queen");
            put(farm, 0, GlyphidEggs.warm(GlyphidEggs.ROYAL_BROOD, true, helper.getLevel().getGameTime()));
        });
        helper.runAfterDelay(55, () -> {
            helper.assertTrue(farm.hasQueen(), "royal egg not taken");
            put(farm, 0, new ItemStack(Items.SUGAR, 16));
            farm.grow(0);
        });
        helper.runAfterDelay(80, farm::ripen);
        helper.runAfterDelay(105, () -> {
            helper.assertTrue(made(farm, stack -> GlyphidEggs.is(stack) && GlyphidEggs.caste(stack).equals(Broods.caste("scout"))) == 1, "state " + farm.readout(FarmMachine.STATE) + ", caste " + farm.caste());
            put(farm, 0, new ItemStack(Items.BEEF, 16));
        });
        helper.runAfterDelay(130, farm::ripen);
        helper.runAfterDelay(155, () -> {
            helper.assertTrue(made(farm, GlyphidEggs::is) == 2 && Broods.caste("grunt").equals(farm.caste()), "eggs " + made(farm, GlyphidEggs::is) + ", caste " + farm.caste());
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "glyphid_weak", timeoutTicks = 300)
    public static void weakSupplySlowsLayingButHoldsTheQueen(GameTestHelper helper) {
        FarmMachine farm = unpowered(helper);
        helper.onEachTick(() -> farm.getParts().forEach(part -> {
            if (part instanceof EnergyHatchPartMachine hatch) hatch.energyContainer.changeEnergy(64);
        }));
        put(farm, 0, new ItemStack(Items.SUGAR, 64));
        farm.setPace(4);
        farm.grow(0);
        helper.runAfterDelay(240, () -> {
            helper.assertTrue(farm.readout(FarmMachine.STATE) == FarmMachine.WEAK, "state " + farm.readout(FarmMachine.STATE));
            helper.assertTrue(farm.readout(FarmMachine.STRAIN) <= 3, "strain " + farm.readout(FarmMachine.STRAIN));
            int egg = farm.readout(FarmMachine.EGG);
            helper.assertTrue(egg > 5 && egg < 38, "egg " + egg);
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "glyphid_breakout", timeoutTicks = 300)
    public static void queenWithoutPowerBreaksOutAndFoundsANest(GameTestHelper helper) {
        AtomicBoolean on = new AtomicBoolean(true);
        FarmMachine farm = farm(helper, on);
        BlockPos foot = farm.foot(), controller = farm.getBlockPos();
        put(farm, 0, new ItemStack(Items.BEEF, 16));
        farm.grow(0.9);
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(farm.readout(FarmMachine.STRAIN) < 90, "strain does not fall with power: " + farm.readout(FarmMachine.STRAIN));
            on.set(false);
        });
        helper.runAfterDelay(80, () -> helper.succeedWhen(() -> {
            helper.assertTrue(helper.getLevel().getBlockEntity(controller) == null, "still held, strain " + farm.readout(FarmMachine.STRAIN));
            Colony nest = Colonies.nearest(helper.getLevel(), foot.getX(), foot.getZ());
            helper.assertTrue(nest != null && Math.abs(nest.x - foot.getX()) <= 1 && Math.abs(nest.z - foot.getZ()) <= 1, "no nest here");
        }));
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "glyphid_incubator", timeoutTicks = 200)
    public static void halfFullHatchesFastestAndYields(GameTestHelper helper) {
        IncubatorMachine row = incubator(helper, 4, new AtomicBoolean(true));
        put(row, 0, egg(helper, "grunt", 8));
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(row.readout(IncubatorMachine.BUSY) == 2 && row.readout(IncubatorMachine.PACE) == 100, "busy " + row.readout(IncubatorMachine.BUSY) + ", pace " + row.readout(IncubatorMachine.PACE));
            row.setWanted(4);
        });
        helper.runAfterDelay(90, () -> {
            helper.assertTrue(row.readout(IncubatorMachine.BUSY) == 4 && row.readout(IncubatorMachine.PACE) == 10, "busy " + row.readout(IncubatorMachine.BUSY) + ", pace " + row.readout(IncubatorMachine.PACE));
            row.ripen(0);
        });
        helper.runAfterDelay(115, () -> {
            int chitin = made(row, stack -> stack.is(GlyphidContent.CHITIN.get()));
            helper.assertTrue(chitin == 4, "chitin " + chitin);
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "glyphid_incubator_weak", timeoutTicks = 200)
    public static void armLeavesOutEggsTheHatchCannotCarry(GameTestHelper helper) {
        IncubatorMachine row = incubator(helper, 4, new AtomicBoolean(true));
        put(row, 0, egg(helper, "nuclear", 1));
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(row.readout(IncubatorMachine.BUSY) == 0 && row.readout(IncubatorMachine.STATE) == IncubatorMachine.WEAK, "busy " + row.readout(IncubatorMachine.BUSY) + ", state " + row.readout(IncubatorMachine.STATE));
            put(row, 0, egg(helper, "grunt", 1));
        });
        helper.runAfterDelay(90, () -> {
            helper.assertTrue(row.readout(IncubatorMachine.BUSY) == 1 && row.readout(IncubatorMachine.STATE) == IncubatorMachine.HATCHING, "busy " + row.readout(IncubatorMachine.BUSY) + ", state " + row.readout(IncubatorMachine.STATE));
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "glyphid_incubator_dark", timeoutTicks = 200)
    public static void ripeEggWithoutPowerHatchesForReal(GameTestHelper helper) {
        AtomicBoolean on = new AtomicBoolean(true);
        IncubatorMachine row = incubator(helper, 2, on);
        put(row, 0, egg(helper, "grunt", 1));
        AABB near = row.structureBounds().inflate(12);
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(row.readout(IncubatorMachine.BUSY) == 1, "busy " + row.readout(IncubatorMachine.BUSY));
            on.set(false);
        });
        helper.runAfterDelay(90, () -> {
            helper.assertTrue(row.readout(IncubatorMachine.STATE) == IncubatorMachine.NO_POWER, "state " + row.readout(IncubatorMachine.STATE));
            row.ripen(0);
        });
        helper.runAfterDelay(95, () -> helper.succeedWhen(() -> helper.assertTrue(
                helper.getLevel().getEntitiesOfClass(EntityGlyphid.class, near).size() == 1 && row.egg(0) == null && made(row, stack -> !stack.isEmpty()) == 0, "nothing hatched")));
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "glyphid_crate", timeoutTicks = 200)
    public static void crateKeepsEggsColdOnlyWithPower(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(BASE);
        helper.getLevel().setBlockAndUpdate(at, GlyphidContent.COLD_CRATE.getBlock().defaultBlockState());
        ColdCrateMachine crate = (ColdCrateMachine) helper.getLevel().getBlockEntity(at);
        AtomicBoolean on = new AtomicBoolean(true);
        helper.onEachTick(() -> crate.energyContainer.setEnergyStored(on.get() ? crate.energyContainer.getEnergyCapacity() : 0));
        crate.eggs.storage.setStackInSlot(0, egg(helper, "grunt", 3));
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(GlyphidEggs.isCold(crate.eggs.getStackInSlot(0)), "egg still warm");
            on.set(false);
        });
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(!GlyphidEggs.isCold(crate.eggs.getStackInSlot(0)) && crate.eggs.getStackInSlot(0).getCount() == 3, "egg still cold");
            helper.succeed();
        });
    }
}
