package com.norwood.wfcore.integration.combinedassault;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.wf.combinedassault.naval.ShipBerth;
import org.jetbrains.annotations.Nullable;

/** CA side of {@link Shipyard}; reached only through it. */
final class CombinedAssaultShips {

    private CombinedAssaultShips() {}

    static @Nullable Shipyard.Berth berth(ResourceLocation ship, Vec3 quay, float yaw, double surface) {
        ShipBerth own = ShipBerth.of(ship, quay, yaw, surface);
        return own == null ? null : new Shipyard.Berth(ship, own.origin(), yaw, own.hull());
    }

    static boolean clear(Shipyard.Berth berth, Level level) {
        return ShipBerth.clear(level, berth.hull());
    }

    static boolean taken(Shipyard.Berth berth, Level level) {
        return !ShipBerth.lying(level, berth.origin(), berth.hull()).isEmpty();
    }
}
