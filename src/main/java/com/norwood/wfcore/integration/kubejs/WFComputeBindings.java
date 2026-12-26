package com.norwood.wfcore.integration.kubejs;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.core.registries.BuiltInRegistries;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.compute.WFComputeScripts;
import com.norwood.wfcore.common.fluid.CoolantRegistry;

import javax.annotation.Nullable;

/**
 * {@code WFCompute} in startup scripts: coolant fluids and ambient temperatures. Applied after the built-in
 * defaults, which it can override or remove; unknown ids are skipped with a warning.
 *
 * <pre>{@code
 * WFCompute
 *     .coolant('gtceu:nitrogen').heatCapacity(10.0).hotVariant('gtceu:hot_nitrogen').register()
 *     .removeCoolant('minecraft:water')
 * WFCompute.config().ambientNether(75)
 * }</pre>
 */
public class WFComputeBindings {

    private static final WFComputeConfigBinding CONFIG = new WFComputeConfigBinding();

    /** Begin defining a coolant fluid; finish with {@code .register()}. */
    public CoolantBuilder coolant(String fluidId) {
        return new CoolantBuilder(this, fluidId);
    }

    public WFComputeBindings removeCoolant(String fluidId) {
        WFComputeScripts.enqueue(() -> {
            Fluid fluid = resolveFluid(fluidId);
            if (fluid != null) CoolantRegistry.unregister(fluid);
        });
        return this;
    }

    /** Accessor for the global compute tunables (see {@link WFComputeConfigBinding}). */
    public WFComputeConfigBinding config() {
        return CONFIG;
    }

    @Nullable
    static Fluid resolveFluid(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) {
            WFCore.LOGGER.warn("[WFCompute] invalid fluid id '{}'", id);
            return null;
        }
        Fluid fluid = BuiltInRegistries.FLUID.get(rl);
        if (fluid == null || fluid == Fluids.EMPTY) {
            WFCore.LOGGER.warn("[WFCompute] unknown fluid '{}' - is the providing mod loaded?", id);
            return null;
        }
        return fluid;
    }

    /** Fluent builder for a coolant fluid: heat capacity plus an optional hot output variant. */
    public static final class CoolantBuilder {

        private final WFComputeBindings owner;
        private final String fluidId;
        private double heatCapacity = 1.0;
        @Nullable
        private String hotVariantId;

        private CoolantBuilder(WFComputeBindings owner, String fluidId) {
            this.owner = owner;
            this.fluidId = fluidId;
        }

        /** EU carried per mB — higher = stronger active cooling. */
        public CoolantBuilder heatCapacity(double heatCapacity) {
            this.heatCapacity = heatCapacity;
            return this;
        }

        /** Optional fluid produced when this coolant is spent (e.g. hot coolant). Omit to consume it outright. */
        public CoolantBuilder hotVariant(String fluidId) {
            this.hotVariantId = fluidId;
            return this;
        }

        public WFComputeBindings register() {
            double cap = heatCapacity;
            String hotId = hotVariantId;
            WFComputeScripts.enqueue(() -> {
                Fluid cold = resolveFluid(fluidId);
                if (cold == null) return;
                Fluid hot = hotId == null ? null : resolveFluid(hotId);
                CoolantRegistry.register(cold, hot, cap);
            });
            return owner;
        }
    }
}
