package com.norwood.wfcore.power.rtg;

import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * {@code WFRtg} in startup scripts: which multiblocks take an RTG hatch.
 *
 * <pre>{@code
 * WFRtg.allow('wfcore:drill_rig')
 * WFRtg.disallow('gtceu:ev_fluid_drilling_rig')
 * }</pre>
 */
public final class RtgBindings {

    public void allow(String machine) {
        RtgWhitelist.allow(ResourceLocation.parse(machine));
    }

    public void disallow(String machine) {
        RtgWhitelist.disallow(ResourceLocation.parse(machine));
    }

    public List<String> machines() {
        return RtgWhitelist.all().stream().map(ResourceLocation::toString).sorted().toList();
    }
}
