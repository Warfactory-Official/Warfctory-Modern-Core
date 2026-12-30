package com.norwood.wfcore.reactor;

import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags;
import com.gregtechceu.gtceu.api.fluids.FluidBuilder;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import com.norwood.wfcore.WFCore;

public final class ReactorMaterials {

    public static MaterialRegistryEntry HighPressureSteam;
    public static MaterialRegistryEntry SuperheatedSteam;
    public static MaterialRegistryEntry SupercriticalSteam;

    private ReactorMaterials() {}

    public static void init() {
        HighPressureSteam = steam("high_pressure_steam", 0xE4E4E4, 573);
        SuperheatedSteam = steam("superheated_steam", 0xF2DCC8, 723);
        SupercriticalSteam = steam("supercritical_steam", 0xFFC9A0, 873);
        com.norwood.wfcore.reactor.pwr.PwrMaterials.init();
    }

    private static MaterialRegistryEntry steam(String id, int color, int kelvin) {
        return WFCore.WF_MACHINES.material(id, b -> b
                .gas(new FluidBuilder().temperature(kelvin))
                .color(color)
                .flags(MaterialFlags.DISABLE_DECOMPOSITION)
                .components(GTMaterials.Hydrogen, 2, GTMaterials.Oxygen, 1));
    }
}
