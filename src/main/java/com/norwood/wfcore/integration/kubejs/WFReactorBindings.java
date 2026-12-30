package com.norwood.wfcore.integration.kubejs;

import net.minecraft.resources.ResourceLocation;

import com.norwood.wfcore.reactor.ReactorTuning;

import java.util.Map;

/**
 * {@code WFReactors} in startup scripts: every number of every reactor, and any item as fuel. An unknown name fails the
 * launch with the list of valid ones.
 *
 * <pre>{@code
 * WFReactors.reactor('zirnox')
 *     .set('max_heat', 80000)
 *     .fuel('wfcore:zirnox_uranium', { heat: 12, life: 200000 }, 'wfcore:zirnox_uranium_spent')
 *     .removeFuel('wfcore:zirnox_thorium')
 * }</pre>
 */
public class WFReactorBindings {

    /**
     * One of {@code common, research, research_targets, pile, zirnox, rbmk, pwr, watz, rod_crane}, or of the generators
     * {@code pwr_coolant, heat, stirling, stirling_plungers, engine, engine_cylinders, steam_turbine, gas_turbine, turbine_rotors}; {@code cable} for DC cable loss, {@code storage} for battery wear, {@code material_radiation} for
     * RAD/s per ingot of GregTech materials. A fluid fuel is given by its bucket, a cylinder
     * or rotor material by its plate.
     */
    public Reactor reactor(String name) {
        return new Reactor(name);
    }

    public record Reactor(String name) {

        public Reactor set(String key, double value) {
            ReactorTuning.enqueue(() -> ReactorTuning.byName(name).set(key, value));
            return this;
        }

        /** Changes the given columns of a fuel, adding the fuel when the reactor does not have it. */
        public Reactor fuel(ResourceLocation item, Map<String, Double> values) {
            ReactorTuning.enqueue(() -> values.forEach((key, value) -> ReactorTuning.byName(name).setFuel(item, key, value)));
            return this;
        }

        /** As above, and sets what the item turns into when used up. */
        public Reactor fuel(ResourceLocation item, Map<String, Double> values, ResourceLocation spent) {
            fuel(item, values);
            ReactorTuning.enqueue(() -> ReactorTuning.byName(name).setSpent(item, spent));
            return this;
        }

        public Reactor removeFuel(ResourceLocation item) {
            ReactorTuning.enqueue(() -> ReactorTuning.byName(name).removeFuel(item));
            return this;
        }
    }
}
