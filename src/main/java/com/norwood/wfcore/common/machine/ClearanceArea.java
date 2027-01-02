package com.norwood.wfcore.common.machine;

import net.minecraft.world.phys.AABB;

/** A multiblock with room to keep clear, shown by the green box while sneaking. Tracked by {@link VehicleFactoryOverlayTracker}. */
public interface ClearanceArea {

    boolean isFormed();

    AABB getClearanceBox();
}
