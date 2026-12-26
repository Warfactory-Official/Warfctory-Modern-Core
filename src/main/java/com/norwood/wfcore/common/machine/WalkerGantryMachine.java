package com.norwood.wfcore.common.machine;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;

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
    protected int getClearanceHeight() {
        return 8;
    }
}
