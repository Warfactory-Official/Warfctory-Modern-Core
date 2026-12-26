package com.norwood.wfcore.integration.combinedassault.rail;

import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;

import com.wf.combinedassault.rail.car.RailCar;

/** Rail cars are filled and emptied by the stations or by hand, not by hoppers. Safe without CombinedAssault. */
public final class CarAccess {

    private static final boolean TRAINS = ModList.get().isLoaded("combinedassault");

    private CarAccess() {}

    public static boolean closed(Entity entity) {
        return TRAINS && entity instanceof RailCar;
    }
}
