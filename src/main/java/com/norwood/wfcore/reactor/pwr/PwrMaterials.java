package com.norwood.wfcore.reactor.pwr;

import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags;
import com.gregtechceu.gtceu.api.fluids.FluidBuilder;

import com.norwood.wfcore.WFCore;

/** Coolants of the pressurised water reactor. */
public final class PwrMaterials {

    private PwrMaterials() {}

    public static void init() {
        liquid("heavy_water", 0x2F4FC0, 293);
        liquid("hot_heavy_water", 0x8A6FD0, 573);
        liquid("liquid_sodium", 0xB4BAD8, 473);
        liquid("hot_liquid_sodium", 0xF0A050, 773);
    }

    private static void liquid(String id, int color, int kelvin) {
        WFCore.WF_MACHINES.material(id, b -> b
                .liquid(new FluidBuilder().temperature(kelvin))
                .color(color)
                .flags(MaterialFlags.DISABLE_DECOMPOSITION));
    }
}
