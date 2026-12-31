package com.norwood.wfcore.air;

import net.minecraft.resources.ResourceLocation;

/**
 * {@code WFAir} in startup scripts: what the air collector finds where. A place is a dimension, or {@code wfcore:swamp},
 * {@code wfcore:cave} or {@code wfcore:height} for what these add. Other numbers: {@code WFReactors}, {@code air_collector}.
 *
 * <pre>{@code
 * WFAir.clear('wfworld:mars')
 * WFAir.gas('wfworld:mars', 'gtceu:carbon_dioxide', 0.95, 1)
 * WFAir.gas('wfworld:mars', 'gtceu:argon', 0.02, 2)
 * }</pre>
 */
public final class AirBindings {

    /** @param share of the air, up to 1; @param cut lowest setting of the dial that yields it, 1 to 4 */
    public void gas(String place, String fluid, double share, int cut) {
        if (share <= 0 || share > 1) throw new IllegalArgumentException("Share of " + fluid + " must be above 0, up to 1: " + share);
        if (cut < 1 || cut > AirMix.CUTS) throw new IllegalArgumentException("Cut of " + fluid + " must be 1 to 4: " + cut);
        AirMix.put(ResourceLocation.parse(place), new AirMix.Gas(ResourceLocation.parse(fluid), share, cut));
    }

    public void clear(String place) {
        AirMix.clear(ResourceLocation.parse(place));
    }
}
