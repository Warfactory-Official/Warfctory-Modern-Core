package com.norwood.wfcore.reactor.pwr;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.material.Fluid;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorTuning;

import org.jetbrains.annotations.Nullable;

/**
 * Closed loop coolants, {@code WFReactors.reactor('pwr_coolant')}. A row is given by the bucket of the cold fluid, its
 * {@code spent} item is the bucket of the hot one. Water is not a row.
 */
public final class PwrCoolant {

    static final ReactorTuning TUNING = ReactorTuning.create("pwr_coolant");

    /** Share of the carried heat that becomes steam in the exchanger. */
    static final ReactorTuning.Setting EFFICIENCY = TUNING.setting("exchanger_efficiency", 0.97);
    static final ReactorTuning.Setting EXCHANGER_MOST = TUNING.setting("exchanger_max_heat_per_tick", 100_000);

    static final ReactorTuning.Column MODERATION = TUNING.column("moderation", 1);
    static final ReactorTuning.Column COOLING = TUNING.column("cooling", 1);
    static final ReactorTuning.Column HEAT_PER_MB = TUNING.column("heat_per_mb", 80);
    /** What the primary pumps carry, EU/t. */
    static final ReactorTuning.Column MOST_HEAT = TUNING.column("max_heat_per_tick", 100_000);
    /** Charge of the vessel per cell inside the walls. */
    static final ReactorTuning.Column FILL = TUNING.column("fill_mb_per_cell", 500);
    static final ReactorTuning.Column BLAST = TUNING.column("meltdown_blast_factor", 1);
    /** Blocks past the walls that catch fire at a meltdown. */
    static final ReactorTuning.Column FIRE = TUNING.column("meltdown_fire_reach", 0);
    static final ReactorTuning.Column WET_BLAST = TUNING.column("water_contact_blast_factor", 1);

    private PwrCoolant() {}

    static void init() {
        add("heavy_water", PwrSim.Coolant.HEAVY_WATER);
        add("liquid_sodium", PwrSim.Coolant.SODIUM)
                .with(BLAST, 1.4)
                .with(FIRE, 4)
                .with(WET_BLAST, 1.5);
    }

    private static ReactorTuning.Fuel add(String id, PwrSim.Coolant coolant) {
        return TUNING.addFuel(WFCore.id(id + "_bucket"))
                .with(MODERATION, coolant.moderation())
                .with(COOLING, coolant.cooling())
                .with(HEAT_PER_MB, coolant.heatPerMb())
                .spent(WFCore.id("hot_" + id + "_bucket"));
    }

    /** The fluid {@code wfcore:<id>}. */
    static Fluid cold(String id) {
        return BuiltInRegistries.FLUID.getOptional(WFCore.id(id)).orElseThrow();
    }

    /** Row of the cold {@code fluid}, or null. */
    @Nullable
    static ReactorTuning.Fuel of(Fluid cold) {
        for (ReactorTuning.FluidFuel coolant : TUNING.fluidFuels()) {
            if (coolant.fluid() == cold) return coolant.row();
        }
        return null;
    }

    static Fluid hot(ReactorTuning.Fuel row) {
        if (row.spentStack().getItem() instanceof BucketItem bucket) return bucket.content;
        throw new IllegalStateException("Coolant " + row.item + " has no bucket of a hot fluid");
    }
}
