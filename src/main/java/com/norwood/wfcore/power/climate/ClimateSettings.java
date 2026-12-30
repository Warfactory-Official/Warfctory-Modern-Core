package com.norwood.wfcore.power.climate;

import com.norwood.wfcore.reactor.ReactorTuning;

/** Script settings {@code climate}; machines with their own settings keep their climate numbers there. */
public final class ClimateSettings {

    private ClimateSettings() {}

    public static final ReactorTuning TUNING = ReactorTuning.create("climate");

    /** Site temperature at which a transformer behaves as rated. */
    public static final ReactorTuning.Setting TRANSFORMER_REFERENCE = TUNING.setting("transformer_reference_celsius", 19);
    public static final ReactorTuning.Setting TRANSFORMER_PER_DEGREE = TUNING.setting("transformer_kelvin_per_degree", 1);

    /** Lines beyond which a site counts as cold, hot or humid. */
    public static final ReactorTuning.Setting COLD_BELOW = TUNING.setting("cold_site_below_celsius", 5);
    public static final ReactorTuning.Setting HOT_ABOVE = TUNING.setting("hot_site_above_celsius", 25);
    public static final ReactorTuning.Setting HUMID_ABOVE = TUNING.setting("humid_site_above_downfall", 0.85);

    /** Boilers: blocks below the natural ground where steam starts to suffer and where it stops getting worse. */
    public static final ReactorTuning.Setting DEPTH_FREE = TUNING.setting("boiler_depth_without_loss", 10);
    public static final ReactorTuning.Setting DEPTH_FULL = TUNING.setting("boiler_depth_of_most_loss", 60);
    public static final ReactorTuning.Setting DEPTH_LOSS = TUNING.setting("boiler_most_steam_lost_to_depth", 0.15);
    /** Boilers: blocks above the sea. */
    public static final ReactorTuning.Setting HILL_FROM = TUNING.setting("boiler_height_where_gain_starts", 20);
    public static final ReactorTuning.Setting HILL_FULL = TUNING.setting("boiler_height_of_most_gain", 80);
    public static final ReactorTuning.Setting HILL_GAIN = TUNING.setting("boiler_most_steam_gained_by_height", 0.05);

    public static void init() {}
}
