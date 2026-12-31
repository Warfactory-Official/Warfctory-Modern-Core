package com.norwood.wfcore.integration.wfweight;

import com.wf.combinedassault.cargo.HoldRules;
import net.neoforged.fml.ModList;

public final class LogisticsRules {

    private LogisticsRules() {}

    public static void install() {
        if (!WeightGate.isLoaded()) {
            return;
        }
        StoredWeights.register();
        if (ModList.get().isLoaded("combinedassault") && ModList.get().isLoaded("ae2")) {
            HoldRules.refuse(CellCargo::refused);
        }
    }
}
