package com.norwood.wfcore.power.storage;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorTuning;

/**
 * {@code WFReactors.reactor('storage')}. A battery item's row: {@code capacity} (factor) and {@code wear} (rate), set
 * with {@code .fuel(item, {capacity: 1, wear: 1})}.
 */
public final class StorageTuning {

    private StorageTuning() {}

    public static final ReactorTuning TUNING = ReactorTuning.create("storage");

    public static final ReactorTuning.Setting LIFE = TUNING.setting("life", 500);
    public static final ReactorTuning.Setting STRESS_FULL = TUNING.setting("stress_full", 0.25);
    public static final ReactorTuning.Setting STRESS_EMPTY = TUNING.setting("stress_empty", 4);
    public static final ReactorTuning.Setting STRESS_EXPONENT = TUNING.setting("stress_exponent", 3);
    public static final ReactorTuning.Setting DEAD_FLOOR = TUNING.setting("dead_floor", 0.6);
    public static final ReactorTuning.Setting REFURBISH_LOSS = TUNING.setting("refurbish_loss", 0.3);
    public static final ReactorTuning.Setting KITS_PER_BLOCK = TUNING.setting("refurbish_kits_per_block", 1);
    public static final ReactorTuning.Setting BATTERY_MAX_TICKS = TUNING.setting("battery_max_ticks", 12_000);
    public static final ReactorTuning.Setting SUBSTATION_TICKS = TUNING.setting("substation_ticks", 24_000);
    public static final ReactorTuning.Setting SUBSTATION_AMPS = TUNING.setting("substation_amps", 16);
    public static final ReactorTuning.Setting SUBSTATION_BLOCKS = TUNING.setting("substation_blocks", 162);
    public static final ReactorTuning.Setting SUBSTATION_WEAR = TUNING.setting("substation_wear_rate", 1);
    public static final ReactorTuning.Setting SUBSTATION_LOSS = TUNING.setting("substation_round_trip_loss", 0.15);
    public static final ReactorTuning.Setting SUBSTATION_LEAK = TUNING.setting("substation_leak_per_hour", 0.05);
    public static final ReactorTuning.Setting COLD_BELOW = TUNING.setting("cold_below", 10);
    public static final ReactorTuning.Setting COLD_CAPACITY = TUNING.setting("cold_capacity_per_degree", 0.005);
    public static final ReactorTuning.Setting COLD_CAPACITY_MIN = TUNING.setting("cold_capacity_min", 0.75);
    public static final ReactorTuning.Setting COLD_CHARGE = TUNING.setting("cold_charge_per_degree", 0.01);
    public static final ReactorTuning.Setting COLD_CHARGE_MIN = TUNING.setting("cold_charge_min", 0.5);
    public static final ReactorTuning.Setting HOT_ABOVE = TUNING.setting("hot_above", 30);
    public static final ReactorTuning.Setting HEAT_WEAR = TUNING.setting("heat_wear_per_degree", 0.02);

    public static final ReactorTuning.Column CAPACITY = TUNING.column("capacity", 1);
    public static final ReactorTuning.Column WEAR = TUNING.column("wear", 1);

    static {
        for (String tier : new String[] { "lv", "mv", "hv" }) {
            row("gtceu", tier + "_sodium_battery", 0.5);
            row("gtceu", tier + "_lithium_battery", 1.5);
        }
        row(WFCore.MOD_ID, "lv_lead_acid_battery", 2);
        row(WFCore.MOD_ID, "mv_lead_acid_battery", 2);
    }

    private static void row(String namespace, String item, double wear) {
        TUNING.addFuel(ResourceLocation.fromNamespaceAndPath(namespace, item)).with(WEAR, wear);
    }

    /** Declares the settings and rows. */
    static void init() {}

    public static double capacityFactor(ItemStack stack) {
        ReactorTuning.Fuel row = TUNING.fuel(stack);
        return row == null ? CAPACITY.fallback() : row.get(CAPACITY);
    }

    public static double wearRate(ItemStack stack) {
        ReactorTuning.Fuel row = TUNING.fuel(stack);
        return row == null ? WEAR.fallback() : row.get(WEAR);
    }

    public static double stress(double level) {
        return Wear.stress(level, STRESS_FULL.get(), STRESS_EMPTY.get(), STRESS_EXPONENT.get());
    }

    public static long usable(long nominal, BatteryWear wear) {
        return Wear.usable(nominal, wear.wear(), wear.refurbs(), DEAD_FLOOR.get(), REFURBISH_LOSS.get());
    }

    public static double coldCapacity(double temperature) {
        return Wear.cold(temperature, COLD_BELOW.get(), COLD_CAPACITY.get(), COLD_CAPACITY_MIN.get());
    }

    public static double coldCharge(double temperature) {
        return Wear.cold(temperature, COLD_BELOW.get(), COLD_CHARGE.get(), COLD_CHARGE_MIN.get());
    }

    public static double heatWear(double temperature) {
        return Wear.heat(temperature, HOT_ABOVE.get(), HEAT_WEAR.get());
    }
}
