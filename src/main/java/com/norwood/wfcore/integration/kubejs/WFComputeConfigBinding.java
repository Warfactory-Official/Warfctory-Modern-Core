package com.norwood.wfcore.integration.kubejs;

import com.norwood.wfcore.power.climate.Climate;
import com.norwood.wfcore.common.compute.WFComputeScripts;

/** Reached with {@code WFCompute.config()} in startup scripts; setters chain. */
public final class WFComputeConfigBinding {

    /** °C in the Nether (default 70). */
    public WFComputeConfigBinding ambientNether(double v) {
        WFComputeScripts.enqueue(() -> Climate.ambientNether(v));
        return this;
    }

    /** °C in the End (default 5). */
    public WFComputeConfigBinding ambientEnd(double v) {
        WFComputeScripts.enqueue(() -> Climate.ambientEnd(v));
        return this;
    }

    /** Biome base temperature to °C, factor (default 30). */
    public WFComputeConfigBinding ambientBiomeScale(double v) {
        WFComputeScripts.enqueue(() -> Climate.ambientBiomeScale(v));
        return this;
    }

    /** Biome base temperature to °C, offset (default -5). */
    public WFComputeConfigBinding ambientBiomeOffset(double v) {
        WFComputeScripts.enqueue(() -> Climate.ambientBiomeOffset(v));
        return this;
    }

    public double getAmbientNether() {
        return Climate.ambientNether();
    }

    public double getAmbientEnd() {
        return Climate.ambientEnd();
    }

    public double getAmbientBiomeScale() {
        return Climate.ambientBiomeScale();
    }

    public double getAmbientBiomeOffset() {
        return Climate.ambientBiomeOffset();
    }
}
