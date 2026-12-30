package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;

import net.minecraft.server.level.ServerLevel;

import org.jetbrains.annotations.Nullable;

/** Takes heat from the bed whose core its middle stands on, whichever way either of them faces. */
public abstract class HeatUserMachine extends HeatMachine {

    private static final int LOOKUP_PERIOD = 20;

    @Nullable
    private HeaterMachine bed;

    protected HeatUserMachine(BlockEntityCreationInfo info, String[][] slices, String hidden) {
        super(info, slices, hidden);
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        bed = null;
    }

    /** The bed below, looked up again once a second. */
    @Nullable
    protected final HeaterMachine bed(ServerLevel level) {
        if (age % LOOKUP_PERIOD == 1 || bed != null && !bed.isFormed()) bed = HeaterMachine.under(level, base());
        return bed;
    }
}
