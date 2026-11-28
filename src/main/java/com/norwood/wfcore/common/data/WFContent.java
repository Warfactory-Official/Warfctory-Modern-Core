package com.norwood.wfcore.common.data;

import com.norwood.wfcore.pipeline.Pipelines;
import com.norwood.wfcore.powerline.PowerLines;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** Runs at mod construction, before registry events. Materials/machines: GT events instead. */
public final class WFContent {

    private WFContent() {}

    public static void init() {
        WFCreativeTabs.init();
        WF_MACHINES.creativeModeTab(() -> WFCreativeTabs.WFCORE_TAB);
        WFBlocks.init();
        WFItems.init();
        WFMissiles.init();
        WFMolds.init();
        PowerLines.init();
        Pipelines.init();
    }
}
