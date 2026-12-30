package com.norwood.wfcore.power.grid;

/** Added to the Active Transformer for its glow. */
public interface FlowMeter {

    /** Share of the input hatches' rating that flowed in over the last second, percent; 0 = none. Synced. */
    int wfcore$load();
}
