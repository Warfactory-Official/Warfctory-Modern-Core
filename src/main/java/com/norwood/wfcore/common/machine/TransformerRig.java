package com.norwood.wfcore.common.machine;

import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.misc.EnergyContainerList;
import com.gregtechceu.gtceu.api.transfer.fluid.FluidHandlerList;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import com.norwood.wfcore.common.fluid.CoolantRegistry;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;

/**
 * Large Transformer conversion + heat, separated from the multiblock so tests drive it on stub containers.
 * DC->DC redistribution is heatless. AC conversion: {@code AC = eta * DC} both ways, loss => heat.
 */
public final class TransformerRig {

    public static final byte STATUS_OK = 0;
    public static final byte STATUS_NO_SINK = 2;
    public static final byte STATUS_AC_FULL = 3;
    public static final byte STATUS_TRIPPED = 4;

    private static final long MAX_TRANSFER_PER_TICK = Integer.MAX_VALUE;

    public IEnergyContainer powerInput = new EnergyContainerList(new ArrayList<>());
    public IEnergyContainer powerOutput = new EnergyContainerList(new ArrayList<>());
    @Nullable
    public FluidHandlerList coolantInput;
    @Nullable
    public ACHatchPartMachine acIn;
    @Nullable
    public ACHatchPartMachine acOut;

    public final TransformerHeat heat = new TransformerHeat();

    public long converted;
    public byte status;
    public double heatIn;
    public double heatCooled;

    public void tick(boolean enabled) {
        converted = 0;
        status = STATUS_OK;
        long lost = 0;
        if (enabled) {
            long redistributed = powerOutput.changeEnergy(powerInput.getEnergyStored());
            if (redistributed > 0) {
                powerInput.removeEnergy(redistributed);
                converted += redistributed;
            }
            lost += dcToAc() + acToDc();
        }
        heatIn = TransformerHeat.heatOf(lost);
        heatCooled = heat.step(heatIn, this::drawCoolant);
        if (heat.overheated()) {
            if (acIn != null) acIn.trip();
            if (acOut != null) acOut.trip();
        }
    }

    private long dcToAc() {
        if (acOut == null) return 0;
        if (acOut.isTripped()) {
            status = STATUS_TRIPPED;
            return 0;
        }
        double eta = heat.eta();
        long dcAvailable = Math.min(powerInput.getEnergyStored(), MAX_TRANSFER_PER_TICK);
        long acWanted = (long) Math.floor(dcAvailable * eta);
        long acFit = acOut.pushAC(acWanted, true);
        if (acWanted > 0 && acFit <= 0 && converted == 0) {
            status = acOut.hasDestination() ? STATUS_AC_FULL : STATUS_NO_SINK;
        }
        if (acFit <= 0) return 0;
        long pushed = acOut.pushAC(acFit, false);
        if (pushed <= 0) return 0;
        long dc = Math.min(dcAvailable, (long) Math.ceil(pushed / eta));
        powerInput.removeEnergy(dc);
        converted += dc;
        return dc - pushed;
    }

    private long acToDc() {
        if (acIn == null) return 0;
        if (acIn.isTripped()) {
            status = STATUS_TRIPPED;
            return 0;
        }
        double eta = heat.eta();
        long acAvailable = Math.min(acIn.getStored(), MAX_TRANSFER_PER_TICK);
        long space = Math.max(0, powerOutput.getEnergyCapacity() - powerOutput.getEnergyStored());
        long dcWanted = Math.min((long) Math.floor(acAvailable * eta), space);
        if (dcWanted <= 0) return 0;
        long accepted = powerOutput.changeEnergy(dcWanted);
        if (accepted <= 0) return 0;
        long ac = Math.min(acAvailable, (long) Math.ceil(accepted / eta));
        acIn.drainBuffer(ac);
        converted += ac;
        return ac - accepted;
    }

    /** Drains coolant for up to {@code demand} heat units; returns heat removed. */
    private double drawCoolant(double demand) {
        if (coolantInput == null) return 0;
        double removed = 0;
        for (IFluidHandler handler : coolantInput.handlers) {
            for (int i = 0; i < handler.getTanks(); i++) {
                if (removed >= demand) return removed;
                FluidStack stack = handler.getFluidInTank(i);
                if (stack.isEmpty()) continue;
                CoolantRegistry.CoolantSettings settings = CoolantRegistry.get(stack.getFluid());
                if (settings == null) continue;
                double perMb = settings.heatCapacity() * TransformerHeat.COOLANT_FACTOR;
                int mb = (int) Math.min(stack.getAmount(), Math.ceil((demand - removed) / perMb));
                if (mb <= 0) continue;
                FluidStack request = new FluidStack(stack.getFluid(), mb);
                // NotifiableFluidTank#drain is gated by canCapOutput and returns EMPTY for input tanks.
                FluidStack drained = handler instanceof NotifiableFluidTank tank
                        ? tank.drainInternal(request, IFluidHandler.FluidAction.EXECUTE)
                        : handler.drain(request, IFluidHandler.FluidAction.EXECUTE);
                removed += drained.getAmount() * perMb;
            }
        }
        return removed;
    }
}
