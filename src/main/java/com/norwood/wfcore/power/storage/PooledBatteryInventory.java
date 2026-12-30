package com.norwood.wfcore.power.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.transfer.item.CustomItemStackHandler;

import com.norwood.wfcore.power.climate.Climate;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Battery slots of a buffer. While the buffer runs, the charge of its batteries lives in one {@link BatteryPool};
 * every access to a slot writes it back first, so the items are never stale to anyone who can see them.
 */
public class PooledBatteryInventory extends CustomItemStackHandler {

    private final MetaMachine machine;
    private final int tier;
    private final long inputAmpsPerItem;
    @Nullable
    private BatteryPool pool;
    private double temperature = Double.NaN;

    public PooledBatteryInventory(int size, MetaMachine machine, int tier, long inputAmpsPerItem) {
        super(size);
        this.machine = machine;
        this.tier = tier;
        this.inputAmpsPerItem = inputAmpsPerItem;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 1;
    }

    /** The pooled batteries, taken over from the slots if they are not yet. Server only. */
    public BatteryPool pool() {
        if (pool == null) {
            if (Double.isNaN(temperature)) temperature = Climate.ambient(machine.getLevel(), machine.getBlockPos());
            pool = new BatteryPool(stacks, tier, inputAmpsPerItem, temperature);
        }
        return pool;
    }

    public boolean pooled() {
        return pool != null;
    }

    /** Writes charge and wear back to the items and drops the pool. */
    public void flush() {
        BatteryPool current = pool;
        if (current == null) return;
        pool = null;
        current.write();
    }

    /** The stacks without a write back: charges are stale while {@link #pooled()}. */
    public NonNullList<ItemStack> raw() {
        return stacks;
    }

    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        flush();
        return super.getStackInSlot(slot);
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        flush();
        super.setStackInSlot(slot, stack);
    }

    @Override
    public void setStackInSlotNoCallback(int slot, ItemStack stack) {
        flush();
        super.setStackInSlotNoCallback(slot, stack);
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        flush();
        return super.insertItem(slot, stack, simulate);
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        flush();
        return super.extractItem(slot, amount, simulate);
    }

    @Override
    public NonNullList<ItemStack> getStacks() {
        flush();
        return super.getStacks();
    }

    @Override
    public void clear() {
        flush();
        super.clear();
    }

    @Override
    public void dropInventoryInWorld(Level world, BlockPos pos) {
        flush();
        super.dropInventoryInWorld(world, pos);
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.@NotNull Provider provider) {
        flush();
        return super.serializeNBT(provider);
    }

    @Override
    public void deserializeNBT(HolderLookup.@NotNull Provider provider, CompoundTag nbt) {
        pool = null;
        super.deserializeNBT(provider, nbt);
    }
}
