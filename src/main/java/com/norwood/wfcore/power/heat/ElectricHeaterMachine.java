package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;

import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;

import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

import static com.norwood.wfcore.power.heat.HeatContent.*;

public class ElectricHeaterMachine extends HeaterMachine {

    public static final int COOLEST = 600, HOTTEST = 1800, DEGREES = 50;

    private final List<IEnergyContainer> inputs = new ArrayList<>();
    /** Degrees Celsius it holds. */
    @SaveField
    @SyncToClient
    private int thermostat = 1000;

    public ElectricHeaterMachine(BlockEntityCreationInfo info) {
        super(info, HeatBed.ELECTRIC);
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        inputs.clear();
        for (var part : getParts()) {
            for (var handlers : part.getRecipeHandlers()) {
                if (handlers.getHandlerIO() != IO.IN) continue;
                for (Object cap : handlers.getCapability(EURecipeCapability.CAP)) {
                    if (cap instanceof IEnergyContainer energy) inputs.add(energy);
                }
            }
        }
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        inputs.clear();
    }

    public int getThermostat() {
        return thermostat;
    }

    public void setThermostat(int celsius) {
        thermostat = Mth.clamp(celsius, COOLEST, HOTTEST);
        sync("thermostat");
    }

    @Override
    public double temperature() {
        return thermostat;
    }

    @Override
    public double flicker(long time) {
        return 0;
    }

    @Override
    public int maxLevel() {
        return 8;
    }

    @Override
    protected double heatPerLevel() {
        return ELECTRIC_EU.get() * ELECTRIC_EFFICIENCY.get();
    }

    @Override
    protected double supply() {
        double held = 0, room = 0;
        for (IEnergyContainer input : inputs) {
            held += input.getEnergyStored();
            room += input.getEnergyCapacity();
        }
        return room == 0 ? 0 : held / room;
    }

    @Override
    protected double produce(double wanted) {
        long left = Math.round(wanted / ELECTRIC_EFFICIENCY.get());
        long taken = 0;
        for (int i = 0; i < inputs.size() && left > 0; i++) {
            IEnergyContainer input = inputs.get(i);
            long got = -input.changeEnergy(-Math.min(left, input.getEnergyStored()));
            left -= got;
            taken += got;
        }
        return taken * ELECTRIC_EFFICIENCY.get();
    }
}
