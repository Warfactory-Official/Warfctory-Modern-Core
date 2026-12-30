package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;

import net.minecraft.world.level.material.Fluid;

import com.norwood.wfcore.reactor.ReactorTuning;

import static com.norwood.wfcore.power.heat.HeatContent.*;

public class OilBurnerMachine extends HeaterMachine {

    public OilBurnerMachine(BlockEntityCreationInfo info) {
        super(info, HeatBed.OIL);
    }

    @Override
    public int maxLevel() {
        return 8;
    }

    @Override
    protected double heatPerLevel() {
        return OIL_RATE.get();
    }

    @Override
    protected double supply() {
        return hatches.filled(TUNING.fluidFuels().stream().map(ReactorTuning.FluidFuel::fluid).toArray(Fluid[]::new));
    }

    @Override
    protected double produce(double wanted) {
        if (fuel < wanted && age % 5 == 0) {
            for (var liquid : TUNING.fluidFuels()) {
                double perMb = liquid.row().get(OIL_HEAT);
                int need = (int) Math.ceil((wanted * 10 - fuel) / perMb);
                if (need <= 0) break;
                fuel += hatches.drain(liquid.fluid(), need) * perMb;
            }
        }
        double made = Math.min(wanted, fuel);
        fuel -= made;
        return made;
    }
}
