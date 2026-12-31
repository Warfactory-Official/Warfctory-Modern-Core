package com.norwood.wfcore.glyphid;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import com.wf.wflib.colony.api.GlyphidEggs;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** What a captive queen eats, and what the eggs of each caste are worth in an incubator. Scripts change both. */
public final class Broods {

    /** @param food of one item; an egg takes {@code food_per_egg} */
    public record Feed(ResourceLocation caste, double food) {}

    /**
     * @param euPerTick of one pod, and of a queen laying such eggs at her slowest
     * @param item      null = none
     * @param fluid     null = none
     */
    public record Brood(double seconds, long euPerTick, @Nullable ResourceLocation item, int count, @Nullable ResourceLocation fluid, int millibuckets) {

        public ItemStack stack() {
            return item == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getOptional(item).orElseThrow(() -> new IllegalStateException("Brood of an unknown item: " + item)), count);
        }

        public Fluid liquid() {
            return fluid == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.getOptional(fluid).orElseThrow(() -> new IllegalStateException("Brood of an unknown fluid: " + fluid));
        }
    }

    private static final Map<ResourceLocation, Feed> FEEDS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Brood> BROODS = new ConcurrentHashMap<>();

    static {
        ResourceLocation grunt = caste("grunt"), scout = caste("scout"), blaster = caste("blaster"), bombardier = caste("bombardier"), nuclear = caste("nuclear");
        for (String meat : new String[] { "beef", "porkchop" }) feed("minecraft:" + meat, grunt, 2);
        for (String meat : new String[] { "chicken", "mutton", "rabbit", "rotten_flesh" }) feed("minecraft:" + meat, grunt, 1);
        for (String sweet : new String[] { "sugar", "sweet_berries", "glow_berries" }) feed("minecraft:" + sweet, scout, 1);
        feed("minecraft:gunpowder", blaster, 2);
        feed("gtceu:sulfur_dust", blaster, 1);
        for (String bitter : new String[] { "nether_wart", "cactus", "red_mushroom", "poisonous_potato" }) feed("minecraft:" + bitter, bombardier, 1);
        feed("gtceu:uranium_dust", nuclear, 4);
        BROODS.put(grunt, new Brood(300, 16, id("wfcore:glyphid_chitin"), 4, null, 0));
        BROODS.put(scout, new Brood(300, 24, id("minecraft:ender_pearl"), 2, null, 0));
        BROODS.put(blaster, new Brood(480, 96, id("minecraft:blaze_rod"), 3, null, 0));
        BROODS.put(bombardier, new Brood(480, 96, null, 0, id("gtceu:sulfuric_acid"), 6_000));
        BROODS.put(nuclear, new Brood(1_200, 1_536, id("minecraft:nether_star"), 1, null, 0));
    }

    private Broods() {}

    private static ResourceLocation id(String name) {
        return ResourceLocation.parse(name);
    }

    static ResourceLocation caste(String name) {
        return ResourceLocation.fromNamespaceAndPath("wflib", name);
    }

    static void feed(String item, ResourceLocation caste, double food) {
        FEEDS.put(id(item), new Feed(caste, food));
    }

    static void unfeed(ResourceLocation item) {
        FEEDS.remove(item);
    }

    static void brood(ResourceLocation caste, Brood brood) {
        BROODS.put(caste, brood);
    }

    static void unbrood(ResourceLocation caste) {
        BROODS.remove(caste);
    }

    @Nullable
    public static Feed feed(ItemStack stack) {
        return stack.isEmpty() ? null : FEEDS.get(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    @Nullable
    public static Brood brood(ResourceLocation caste) {
        return BROODS.get(caste);
    }

    /** What an incubator makes of {@code egg}; null = nothing, royal eggs included. */
    @Nullable
    public static Brood brood(ItemStack egg) {
        return GlyphidEggs.is(egg) && !GlyphidEggs.royal(egg) ? brood(GlyphidEggs.caste(egg)) : null;
    }
}
