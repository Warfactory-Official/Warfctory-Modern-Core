package com.norwood.wfcore.power.grid;

/** Added to the Power Substation for its front gauge. */
public interface ChargeGauge {

    /** Charge of the capacitors, percent. Synced. */
    int wfcore$charge();
}
