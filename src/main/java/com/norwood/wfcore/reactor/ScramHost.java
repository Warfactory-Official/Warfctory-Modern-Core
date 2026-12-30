package com.norwood.wfcore.reactor;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** A reactor with a SCRAM button on its shell. */
public interface ScramHost {

    /** Block behind the button. */
    BlockPos scramBlock();

    Vec3 scramButton();

    /** The button is out. */
    boolean isWorkingEnabled();

    /** Stops the reactor; pulls the button out again if it is in. */
    void hitScram();
}
