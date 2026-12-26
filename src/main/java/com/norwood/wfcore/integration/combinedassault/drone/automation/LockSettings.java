package com.norwood.wfcore.integration.combinedassault.drone.automation;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import org.jetbrains.annotations.Nullable;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.misc.LockableFluidTank;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.storage.QuantumChestMachine;
import com.gregtechceu.gtceu.common.machine.storage.QuantumTankMachine;
import com.norwood.wfcore.mixin.QuantumChestLockAccessor;
import com.norwood.wfcore.mixin.QuantumTankLockInvoker;

/**
 * What a tank, chest or output hatch is locked to, never what it holds.
 * A lock on a stack with components is not copied: without them it would refuse what it was locked to.
 */
record LockSettings(@Nullable Fluid fluid, @Nullable Item item) {

    private static final String FLUID = "lockedFluid";
    private static final String ITEM = "lockedItem";
    private static final int ID = 256;

    static void read(BlockEntity block, CompoundTag into) {
        switch (block) {
            case QuantumTankMachine tank -> put(into, tank.getLockedFluid());
            case QuantumChestMachine chest -> {
                ItemStack locked = chest.getLockedItem();
                if (!locked.isEmpty() && locked.isComponentsPatchEmpty()) {
                    into.putString(ITEM, BuiltInRegistries.ITEM.getKey(locked.getItem()).toString());
                }
            }
            case FluidHatchPartMachine hatch -> {
                LockableFluidTank tank = lockable(hatch);
                if (tank != null) {
                    put(into, tank.getLockedFluid().getFluid());
                }
            }
            default -> {}
        }
    }

    private static void put(CompoundTag into, FluidStack locked) {
        if (!locked.isEmpty() && locked.isComponentsPatchEmpty()) {
            into.putString(FLUID, BuiltInRegistries.FLUID.getKey(locked.getFluid()).toString());
        }
    }

    /** As GregTech's screens offer it: nothing else could be unlocked again. */
    @Nullable
    private static LockableFluidTank lockable(FluidHatchPartMachine hatch) {
        return hatch.tank instanceof LockableFluidTank tank && tank.getHandlerIO().support(IO.OUT) ? tank : null;
    }

    /** Anything but a known fluid or item is no lock. */
    static LockSettings parse(CompoundTag tag) {
        Fluid fluid = find(BuiltInRegistries.FLUID, tag.getString(FLUID));
        Item item = find(BuiltInRegistries.ITEM, tag.getString(ITEM));
        return new LockSettings(fluid == Fluids.EMPTY ? null : fluid, item == Items.AIR ? null : item);
    }

    @Nullable
    private static <T> T find(Registry<T> registry, String text) {
        ResourceLocation id = text.length() > ID ? null : ResourceLocation.tryParse(text);
        return id == null ? null : registry.getOptional(id).orElse(null);
    }

    /** A container holding something else stays unlocked. */
    void apply(BlockEntity block) {
        switch (block) {
            case QuantumTankMachine tank when fluid != null ->
                    ((QuantumTankLockInvoker) tank).wfcore$setLocked(new FluidStack(fluid, 1000));
            case QuantumChestMachine chest when item != null -> {
                if (chest.getStored().isEmpty() || chest.getStored().is(item)) {
                    ((QuantumChestLockAccessor) chest).wfcore$lockedItem().setStackInSlot(0, new ItemStack(item));
                }
            }
            case FluidHatchPartMachine hatch when fluid != null -> {
                LockableFluidTank tank = lockable(hatch);
                // GregTech's own refusal of a tank holding another fluid leaves a filter that takes nothing
                if (tank != null && (tank.getFluidInTank(0).isEmpty() || tank.getFluidInTank(0).is(fluid))) {
                    tank.setLocked(true, new FluidStack(fluid, 1));
                }
            }
            default -> {}
        }
    }
}
