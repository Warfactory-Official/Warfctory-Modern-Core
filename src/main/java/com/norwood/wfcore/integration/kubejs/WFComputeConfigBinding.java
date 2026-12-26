package com.norwood.wfcore.integration.kubejs;

import com.norwood.wfcore.common.compute.WFComputeConfig;
import com.norwood.wfcore.common.compute.WFComputeScripts;

/** Reached with {@code WFCompute.config()} in startup scripts; setters chain. */
public final class WFComputeConfigBinding {

    /** °C in the Nether (default 70). */
    public WFComputeConfigBinding ambientNether(double v) {
        WFComputeScripts.enqueue(() -> WFComputeConfig.ambientNether(v));
        return this;
    }

    /** °C in the End (default 5). */
    public WFComputeConfigBinding ambientEnd(double v) {
        WFComputeScripts.enqueue(() -> WFComputeConfig.ambientEnd(v));
        return this;
    }

    /** Biome base temperature to °C, factor (default 30). */
    public WFComputeConfigBinding ambientBiomeScale(double v) {
        WFComputeScripts.enqueue(() -> WFComputeConfig.ambientBiomeScale(v));
        return this;
    }

    /** Biome base temperature to °C, offset (default -5). */
    public WFComputeConfigBinding ambientBiomeOffset(double v) {
        WFComputeScripts.enqueue(() -> WFComputeConfig.ambientBiomeOffset(v));
        return this;
    }

    public double getAmbientNether() {
        return WFComputeConfig.ambientNether();
    }

    public double getAmbientEnd() {
        return WFComputeConfig.ambientEnd();
    }

    public double getAmbientBiomeScale() {
        return WFComputeConfig.ambientBiomeScale();
    }

    public double getAmbientBiomeOffset() {
        return WFComputeConfig.ambientBiomeOffset();
    }
}
