package com.norwood.wfcore.reactor;

import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.common.machine.multiblock.part.MaintenanceHatchPartMachine;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/** Buses, hatches and the maintenance hatch of a formed reactor. */
public final class ReactorHatches {

    private final List<IItemHandlerModifiable> itemsIn = new ArrayList<>();
    private final List<IItemHandlerModifiable> itemsOut = new ArrayList<>();
    private final List<IFluidHandler> fluidsIn = new ArrayList<>();
    private final List<IFluidHandler> fluidsOut = new ArrayList<>();
    private final List<IEnergyContainer> dynamos = new ArrayList<>();
    private final List<IEnergyContainer> supplies = new ArrayList<>();
    @Nullable
    private Fluid reserved;
    private final List<MaintenanceHatchPartMachine> maintenance = new ArrayList<>();

    public void collect(List<MultiblockPartMachine> parts) {
        clear();
        // GregTech's part order differs between loads
        for (MultiblockPartMachine part : parts.stream().sorted(Comparator.comparing(MultiblockPartMachine::getBlockPos)).toList()) {
            if (part instanceof MaintenanceHatchPartMachine hatch) {
                maintenance.add(hatch);
            }
            for (var handlers : part.getRecipeHandlers()) {
                boolean in = handlers.getHandlerIO() == IO.IN;
                for (Object cap : handlers.getCapability(ItemRecipeCapability.CAP)) {
                    if (cap instanceof NotifiableItemStackHandler items) {
                        (in ? itemsIn : itemsOut).add(items.storage);
                    }
                }
                for (Object cap : handlers.getCapability(EURecipeCapability.CAP)) {
                    if (cap instanceof IEnergyContainer energy) (in ? supplies : dynamos).add(energy);
                }
                for (Object cap : handlers.getCapability(FluidRecipeCapability.CAP)) {
                    if (cap instanceof NotifiableFluidTank tank) {
                        (in ? fluidsIn : fluidsOut).addAll(List.of(tank.getStorages()));
                    }
                }
            }
        }
    }

    public void clear() {
        itemsIn.clear();
        itemsOut.clear();
        fluidsIn.clear();
        fluidsOut.clear();
        dynamos.clear();
        supplies.clear();
        maintenance.clear();
    }

    /** Millibuckets of {@code fluid} waiting in the input hatches. */
    public int available(Fluid fluid) {
        int total = 0;
        for (IFluidHandler tank : fluidsIn) {
            total += tank.drain(new FluidStack(fluid, Integer.MAX_VALUE), FluidAction.SIMULATE).getAmount();
        }
        return total;
    }

    /** How full the input buses are with items {@code filter} accepts, 0 to 1. */
    public double filled(Predicate<ItemStack> filter) {
        double held = 0;
        int slots = 0;
        for (IItemHandlerModifiable bus : itemsIn) {
            slots += bus.getSlots();
            for (int slot = 0; slot < bus.getSlots(); slot++) {
                ItemStack stack = bus.getStackInSlot(slot);
                if (!stack.isEmpty() && filter.test(stack)) held += stack.getCount() / (double) stack.getMaxStackSize();
            }
        }
        return slots == 0 ? 0 : held / slots;
    }

    public boolean hasFluidOutput() {
        return !fluidsOut.isEmpty();
    }

    public boolean hasItemOutput() {
        return !itemsOut.isEmpty();
    }

    /** How full the output tanks are, 0 to 1; only those that take {@code fluid}. */
    public double outlet(Fluid fluid) {
        double held = 0, room = 0;
        for (IFluidHandler hatch : fluidsOut) {
            for (int tank = 0; tank < hatch.getTanks(); tank++) {
                FluidStack stack = hatch.getFluidInTank(tank);
                if (!stack.isEmpty() && !stack.is(fluid)) continue;
                held += stack.getAmount();
                room += hatch.getTankCapacity(tank);
            }
        }
        return room == 0 ? 0 : held / room;
    }

    /** How full the input tanks with one of {@code fluids} are, 0 to 1. */
    public double filled(Fluid... fluids) {
        double held = 0, room = 0;
        for (IFluidHandler tank : fluidsIn) {
            for (int i = 0; i < tank.getTanks(); i++) {
                FluidStack stack = tank.getFluidInTank(i);
                for (Fluid fluid : fluids) {
                    if (!stack.is(fluid)) continue;
                    held += stack.getAmount();
                    room += tank.getTankCapacity(i);
                }
            }
        }
        return room == 0 ? 0 : held / room;
    }

    /** Drains up to {@code amount} from the input hatches; returns what was taken. */
    public int drain(Fluid fluid, int amount) {
        int left = amount;
        for (IFluidHandler tank : fluidsIn) {
            if (left <= 0) break;
            left -= tank.drain(new FluidStack(fluid, left), FluidAction.EXECUTE).getAmount();
        }
        return amount - left;
    }

    /** Room for {@code fluid} in the output hatches, capped at {@code amount}. */
    public int space(Fluid fluid, int amount) {
        return push(fluid, amount, FluidAction.SIMULATE);
    }

    /** Fills up to {@code amount} into the output hatches; returns what went in. */
    public int fill(Fluid fluid, int amount) {
        return push(fluid, amount, FluidAction.EXECUTE);
    }

    /** Like {@link #fill}, but into one tank only: that holding {@code fluid}, else an empty one. */
    public int pour(Fluid fluid, int amount) {
        IFluidHandler empty = null;
        for (IFluidHandler tank : fluidsOut) {
            FluidStack held = tank.getFluidInTank(0);
            if (held.is(fluid)) return tank.fill(new FluidStack(fluid, amount), FluidAction.EXECUTE);
            if (empty == null && held.isEmpty() && tank.fill(new FluidStack(fluid, 1), FluidAction.SIMULATE) > 0) empty = tank;
        }
        return empty == null ? 0 : empty.fill(new FluidStack(fluid, amount), FluidAction.EXECUTE);
    }

    /** With several output hatches, one takes only {@code fluid}: that holding it, else one locked to it, else the lowest empty one. */
    public void reserve(Fluid fluid) {
        reserved = fluid;
    }

    @Nullable
    private IFluidHandler reservedTank() {
        if (reserved == null || fluidsOut.size() < 2) return null;
        IFluidHandler locked = null, empty = null;
        for (IFluidHandler tank : fluidsOut) {
            FluidStack held = tank.getFluidInTank(0);
            if (held.is(reserved)) return tank;
            if (!held.isEmpty() || tank.fill(new FluidStack(reserved, 1), FluidAction.SIMULATE) == 0) continue;
            if (empty == null) empty = tank;
            if (locked == null && tank.fill(new FluidStack(Fluids.LAVA, 1), FluidAction.SIMULATE) == 0) locked = tank;
        }
        return locked != null ? locked : empty;
    }

    private int push(Fluid fluid, int amount, FluidAction action) {
        IFluidHandler kept = reservedTank();
        if (kept != null && fluid == reserved) return kept.fill(new FluidStack(fluid, amount), action);
        int left = amount;
        for (IFluidHandler tank : fluidsOut) {
            if (left <= 0) break;
            if (tank != kept) left -= tank.fill(new FluidStack(fluid, left), action);
        }
        return amount - left;
    }

    /** Takes one matching item from the input buses, or {@link ItemStack#EMPTY}. */
    public ItemStack take(Predicate<ItemStack> filter) {
        for (IItemHandlerModifiable bus : itemsIn) {
            for (int slot = 0; slot < bus.getSlots(); slot++) {
                ItemStack stack = bus.getStackInSlot(slot);
                if (!stack.isEmpty() && filter.test(stack)) {
                    ItemStack one = stack.copyWithCount(1);
                    bus.setStackInSlot(slot, stack.copyWithCount(stack.getCount() - 1));
                    return one;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    /** Takes {@code wanted} from one slot of the input buses, all or nothing. */
    public ItemStack take(SizedIngredient wanted) {
        for (IItemHandlerModifiable bus : itemsIn) {
            for (int slot = 0; slot < bus.getSlots(); slot++) {
                ItemStack stack = bus.getStackInSlot(slot);
                if (!wanted.test(stack)) continue;
                bus.setStackInSlot(slot, stack.copyWithCount(stack.getCount() - wanted.count()));
                return stack.copyWithCount(wanted.count());
            }
        }
        return ItemStack.EMPTY;
    }

    /** Whether the output buses have room for all of {@code stack}. */
    public boolean fits(ItemStack stack) {
        ItemStack left = stack;
        for (IItemHandlerModifiable bus : itemsOut) {
            for (int slot = 0; slot < bus.getSlots() && !left.isEmpty(); slot++) left = bus.insertItem(slot, left, true);
        }
        return left.isEmpty();
    }

    /** Puts {@code stack} into the output buses; returns the remainder. */
    public ItemStack give(ItemStack stack) {
        ItemStack left = stack;
        for (IItemHandlerModifiable bus : itemsOut) {
            for (int slot = 0; slot < bus.getSlots() && !left.isEmpty(); slot++) {
                left = bus.insertItem(slot, left, false);
            }
        }
        return left;
    }

    /** Puts {@code eu} into the energy output hatches; returns what they took. */
    public long generate(long eu) {
        long left = eu;
        for (IEnergyContainer dynamo : dynamos) {
            if (left <= 0) break;
            left -= dynamo.changeEnergy(Math.min(left, dynamo.getEnergyCapacity() - dynamo.getEnergyStored()));
        }
        return eu - left;
    }

    /** Takes {@code eu} from the energy input hatches, all or nothing. */
    public boolean consume(long eu) {
        return consume(eu, 0);
    }

    /** {@link #consume(long)}, but never below {@code keep} in the hatches. */
    public boolean consume(long eu, long keep) {
        long stored = 0;
        for (IEnergyContainer supply : supplies) stored += supply.getEnergyStored();
        if (stored < eu + keep) return false;
        for (IEnergyContainer supply : supplies) eu += supply.changeEnergy(-Math.min(eu, supply.getEnergyStored()));
        return true;
    }

    /** EU per tick the energy input hatches can take in. */
    public long inputLimit() {
        long total = 0;
        for (IEnergyContainer supply : supplies) total += supply.getInputVoltage() * supply.getInputAmperage();
        return total;
    }

    /** EU per tick the energy output hatches can pass on. */
    public long outputLimit() {
        long total = 0;
        for (IEnergyContainer dynamo : dynamos) {
            total += dynamo.getOutputVoltage() * dynamo.getOutputAmperage();
        }
        return total;
    }

    /** Open maintenance problems of the worst hatch, 0 to 6. */
    public int problems() {
        int most = 0;
        for (MaintenanceHatchPartMachine hatch : maintenance) most = Math.max(most, hatch.getNumMaintenanceProblems());
        return most;
    }

    void breakSomething() {
        for (MaintenanceHatchPartMachine hatch : maintenance) {
            if (!hatch.isFullAuto()) hatch.causeRandomMaintenanceProblems();
        }
    }
}
