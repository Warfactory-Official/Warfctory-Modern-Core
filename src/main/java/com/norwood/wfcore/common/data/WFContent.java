package com.norwood.wfcore.common.data;

import com.norwood.wfcore.air.AirContent;
import com.norwood.wfcore.bombcore.BombContent;
import com.norwood.wfcore.pipeline.Pipelines;
import com.norwood.wfcore.powerline.PowerLines;
import com.norwood.wfcore.rack.RackProbe;
import com.norwood.wfcore.rack.RackShelfEntity;
import com.norwood.wfcore.sensor.RelayMastMachine;
import com.norwood.wfcore.power.PowerContent;
import com.norwood.wfcore.glyphid.GlyphidContent;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.wood.CharcoalBlocks;
import com.norwood.wfcore.wood.RubberSpecies;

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
        BombContent.init();
        WFMolds.init();
        PowerLines.init();
        RackProbe.registerCommon();
        RelayMastMachine.registerControls();
        RackShelfEntity.register();
        Pipelines.init();
        ReactorContent.init();
        PowerContent.init();
        GlyphidContent.init();
        AirContent.init();
        RubberSpecies.init();
        CharcoalBlocks.init();
    }
}
