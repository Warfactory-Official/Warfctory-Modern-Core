package com.norwood.wfcore.reactor;

import com.gregtechceu.gtceu.api.transfer.item.CustomItemStackHandler;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** Takes its number of slots from the save; the base class keeps that of the constructor and drops the stacks beyond. */
public class ResizableStorage extends CustomItemStackHandler {

    public ResizableStorage(int slots) {
        super(slots);
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        if (nbt.contains("Size")) setSize(nbt.getInt("Size"));
        super.deserializeNBT(provider, nbt);
    }
}
