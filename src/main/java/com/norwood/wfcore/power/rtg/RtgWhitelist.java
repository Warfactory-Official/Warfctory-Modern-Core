package com.norwood.wfcore.power.rtg;

import net.minecraft.resources.ResourceLocation;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Multiblocks that take an RTG hatch. Read when a machine of a type is first made, so changes belong in startup
 * scripts.
 */
public final class RtgWhitelist {

    private static final Set<ResourceLocation> ALLOWED = ConcurrentHashMap.newKeySet();

    static {
        for (String id : new String[] { "wfcore:drill_rig", "wfcore:relay_mast", "wfcore:network_hub",
                "wfcore:radar_station", "wfcore:thermal_station", "wfcore:seismic_station", "wfcore:sonar_station",
                "gtceu:mv_fluid_drilling_rig", "gtceu:hv_fluid_drilling_rig" }) {
            ALLOWED.add(ResourceLocation.parse(id));
        }
    }

    private RtgWhitelist() {}

    public static boolean allows(ResourceLocation machine) {
        return ALLOWED.contains(machine);
    }

    public static void allow(ResourceLocation machine) {
        ALLOWED.add(machine);
    }

    public static void disallow(ResourceLocation machine) {
        ALLOWED.remove(machine);
    }

    public static Set<ResourceLocation> all() {
        return Set.copyOf(ALLOWED);
    }
}
