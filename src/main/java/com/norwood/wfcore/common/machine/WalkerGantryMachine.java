package com.norwood.wfcore.common.machine;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import org.jetbrains.annotations.Nullable;

/** Builds walkers standing, facing out of the frame's open front. */
public class WalkerGantryMachine extends LightGroundVehicleFactoryMachine {

    public WalkerGantryMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    @Override
    public float getSpawnYaw() {
        return getFrontFacing().toYRot();
    }

    @Override
    public BlockPos getSpawnPos(@Nullable ResourceLocation vehicleId) {
        return getSpawnPos();
    }

    @Override
    protected int getClearanceHeight() {
        return 8;
    }
}
