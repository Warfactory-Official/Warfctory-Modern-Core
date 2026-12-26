package com.norwood.wfcore.integration.combinedassault;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

/** CA-free entry to ships' launching places, as {@link VehicleGate}. */
public final class Shipyard {

    /** @param hull keel to surface, {@code origin} of the ship afloat */
    public record Berth(ResourceLocation ship, Vec3 origin, float yaw, AABB hull) {}

    private Shipyard() {}

    /** @param quay middle of its edge; null: not a ship */
    public static @Nullable Berth berth(ResourceLocation ship, Vec3 quay, float yaw, double surface) {
        return VehicleGate.isLoaded() ? CombinedAssaultShips.berth(ship, quay, yaw, surface) : null;
    }

    /** Deep, loaded and nobody there. */
    public static boolean clear(Berth berth, Level level) {
        return CombinedAssaultShips.clear(berth, level);
    }

    /** A vehicle lies there. */
    public static boolean taken(Berth berth, Level level) {
        return CombinedAssaultShips.taken(berth, level);
    }

    public static boolean launch(Berth berth, Level level) {
        return CombinedAssaultVehicles.summon(level, berth.origin, berth.yaw, berth.ship);
    }
}
