package com.norwood.wfcore.power;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.fluids.FluidConstants;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.FluidDrillMachine;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorTestRig;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class FossilFuelGameTest {

    @GameTest(template = ReactorTestRig.ARENA)
    public static void rigTiersStepGently(GameTestHelper helper) {
        int[] tiers = { GTValues.MV, GTValues.HV, GTValues.EV }, output = { 1, 3, 8 }, wear = { 1, 2, 4 };
        for (int i = 0; i < tiers.length; i++) {
            helper.assertTrue(FluidDrillMachine.getRigMultiplier(tiers[i]) == output[i] &&
                    FluidDrillMachine.getDepletionChance(tiers[i]) == wear[i], "tier " + tiers[i] + ": x" +
                            FluidDrillMachine.getRigMultiplier(tiers[i]) + ", wear 1/" +
                            FluidDrillMachine.getDepletionChance(tiers[i]));
        }
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA)
    public static void naturalGasLiquefiesCold(GameTestHelper helper) {
        var liquid = GTMaterials.NaturalGas.getFluid(FluidStorageKeys.LIQUID, 1);
        helper.assertTrue("gtceu:liquid_natural_gas".equals(liquid.getFluidHolder().unwrapKey().orElseThrow().location().toString()),
                "id " + liquid.getFluidHolder());
        helper.assertTrue(liquid.getFluidType().getTemperature() < FluidConstants.CRYOGENIC_FLUID_THRESHOLD,
                "temperature " + liquid.getFluidType().getTemperature());
        helper.assertTrue(!liquid.is(GTMaterials.NaturalGas.getFluid()), "gas and liquid share a fluid");
        helper.succeed();
    }
}
