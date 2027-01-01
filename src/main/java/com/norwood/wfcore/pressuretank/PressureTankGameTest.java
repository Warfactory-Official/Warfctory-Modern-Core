package com.norwood.wfcore.pressuretank;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.WorkableTieredMachine;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PressureTankGameTest {

    private static final BlockPos AT = new BlockPos(2, 2, 2);

    private PressureTankGameTest() {}

    private static WorkableTieredMachine canner(GameTestHelper helper) {
        helper.setBlock(AT, GTMachines.CANNER[GTValues.LV].getBlock());
        var canner = (WorkableTieredMachine) MetaMachine.getMachine(helper.getLevel(), helper.absolutePos(AT));
        helper.onEachTick(() -> canner.energyContainer.setEnergyStored(canner.energyContainer.getEnergyCapacity()));
        return canner;
    }

    @GameTest(template = "powerline_arena", batch = "pressure_tank", timeoutTicks = 400)
    public static void aCannerFillsIt(GameTestHelper helper) {
        var canner = canner(helper);
        canner.importItems.setStackInSlot(0, PressureTank.ITEM.asStack());
        canner.importFluids.setFluidInTank(0, GTMaterials.Oxygen.getFluid(PressureTank.CAPACITY));
        helper.succeedWhen(() -> {
            var held = PressureTank.contents(canner.exportItems.getStackInSlot(0));
            helper.assertTrue(held.is(GTMaterials.Oxygen.getFluid()) && held.getAmount() == PressureTank.CAPACITY, "filled: " + held.copy());
        });
    }

    @GameTest(template = "powerline_arena", batch = "pressure_tank", timeoutTicks = 400)
    public static void aCannerEmptiesIt(GameTestHelper helper) {
        var canner = canner(helper);
        ItemStack tank = filled(GTMaterials.Methane.getFluid(5000));
        canner.importItems.setStackInSlot(0, tank);
        helper.succeedWhen(() -> {
            helper.assertTrue(canner.exportFluids.getFluidInTank(0).getAmount() == 5000, "drained: " + canner.exportFluids.getFluidInTank(0));
            helper.assertTrue(PressureTank.contents(canner.exportItems.getStackInSlot(0)).isEmpty(), "tank back empty");
        });
    }

    @GameTest(template = "powerline_arena", batch = "pressure_tank")
    public static void itHoldsGasAndCryogenicsButNoAcidOrPlasma(GameTestHelper helper) {
        helper.assertTrue(!PressureTank.contents(filled(GTMaterials.Oxygen.getFluid(FluidStorageKeys.LIQUID, 1000))).isEmpty(), "liquid oxygen");
        helper.assertTrue(PressureTank.contents(filled(GTMaterials.SulfuricAcid.getFluid(1000))).isEmpty(), "acid");
        helper.assertTrue(PressureTank.contents(filled(GTMaterials.Helium.getFluid(FluidStorageKeys.PLASMA, 1000))).isEmpty(), "plasma");
        helper.succeed();
    }

    private static ItemStack filled(FluidStack fluid) {
        var handler = FluidUtil.getFluidHandler(PressureTank.ITEM.asStack()).orElseThrow();
        handler.fill(fluid, FluidAction.EXECUTE);
        return handler.getContainer();
    }
}
