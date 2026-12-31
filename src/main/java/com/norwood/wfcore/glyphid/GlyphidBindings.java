package com.norwood.wfcore.glyphid;

import net.minecraft.resources.ResourceLocation;

/**
 * {@code WFGlyphids} in startup scripts: feed of the captive queen and worth of the eggs. Other numbers:
 * {@code WFReactors}, {@code glyphid_farm} and {@code glyphid_incubator}.
 *
 * <pre>{@code
 * WFGlyphids.feed('minecraft:honeycomb', 'wflib:scout', 2)
 * WFGlyphids.removeFeed('minecraft:beef')
 * WFGlyphids.brood('wflib:digger', 400, 96, 'minecraft:obsidian', 4)
 * WFGlyphids.fluidBrood('wflib:bombardier', 480, 96, 'gtceu:sulfuric_acid', 8000)
 * WFGlyphids.removeBrood('wflib:nuclear')
 * }</pre>
 */
public final class GlyphidBindings {

    public void feed(String item, String caste, double food) {
        if (food <= 0) throw new IllegalArgumentException("Feed without food: " + item);
        Broods.feed(item, ResourceLocation.parse(caste), food);
    }

    public void removeFeed(String item) {
        Broods.unfeed(ResourceLocation.parse(item));
    }

    public void brood(String caste, double seconds, long euPerTick, String item, int count) {
        Broods.brood(ResourceLocation.parse(caste), new Broods.Brood(positive(seconds), euPerTick, ResourceLocation.parse(item), count, null, 0));
    }

    public void fluidBrood(String caste, double seconds, long euPerTick, String fluid, int millibuckets) {
        Broods.brood(ResourceLocation.parse(caste), new Broods.Brood(positive(seconds), euPerTick, null, 0, ResourceLocation.parse(fluid), millibuckets));
    }

    public void removeBrood(String caste) {
        Broods.unbrood(ResourceLocation.parse(caste));
    }

    private static double positive(double seconds) {
        if (seconds <= 0) throw new IllegalArgumentException("Brood without time");
        return seconds;
    }
}
