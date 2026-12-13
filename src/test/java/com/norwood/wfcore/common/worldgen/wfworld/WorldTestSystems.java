package com.norwood.wfcore.common.worldgen.wfworld;

import com.wf.wflib.compat.warforge.WarforgeVeinSystem;
import com.wf.wflib.world.api.AllocationSystems;
import com.wf.wflib.world.api.AnomalySiteSystem;
import com.wf.wflib.world.api.PlacedFeatures;

import com.norwood.wfcore.integration.wflib.world.WorldPlugins;

/** Allocation systems the Go fixtures name, registered as a running game would. */
final class WorldTestSystems {

    private static boolean installed;

    private WorldTestSystems() {}

    static synchronized void install() {
        if (installed) {
            return;
        }
        installed = true;
        AllocationSystems.register(PlacedFeatures.SYSTEM);
        AllocationSystems.register(AnomalySiteSystem.INSTANCE);
        AllocationSystems.register(WarforgeVeinSystem.INSTANCE);
        WorldPlugins.install();
    }
}
