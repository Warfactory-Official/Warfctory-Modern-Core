package com.norwood.wfcore.common.deposit;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.registry.GTRegistries;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

/**
 * Runtime registry of {@link DepositType}s. Populated by WFCore's built-in defaults (common setup) and by
 * KubeJS startup scripts ({@code WFDeposits.add(...)}). Read by worldgen (pick a type to place), the deposit
 * block-entity renderer (resolve a texture) and the drilling recipe condition (match by id). Not a Forge
 * registry: types are plain data and may differ between resource reloads.
 */
public final class WFDeposits {

    private static final Map<ResourceLocation, DepositType> REGISTRY = new LinkedHashMap<>();
    private static final List<DepositNode> NODES = new ArrayList<>();
    private static final List<DepositRegion> REGIONS = new ArrayList<>();

    private WFDeposits() {}

    public static DepositType register(DepositType type) {
        REGISTRY.put(type.id(), type);
        return type;
    }

    @Nullable
    public static DepositType get(ResourceLocation id) {
        return REGISTRY.get(id);
    }

    @Nullable
    public static DepositType get(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? null : REGISTRY.get(rl);
    }

    public static void unregister(ResourceLocation id) {
        REGISTRY.remove(id);
    }

    public static Collection<DepositType> all() {
        return REGISTRY.values();
    }

    //////////////////// explicit placements ////////////////////

    public static void registerNode(DepositNode node) {
        NODES.add(node);
    }

    public static void registerRegion(DepositRegion region) {
        REGIONS.add(region);
    }

    public static List<DepositNode> nodesIn(ResourceLocation dimension) {
        return NODES.stream().filter(n -> n.dimension().equals(dimension)).toList();
    }

    public static List<DepositRegion> regionsIn(ResourceLocation dimension) {
        return REGIONS.stream().filter(r -> r.dimension().equals(dimension)).toList();
    }

    public static boolean hasPlacements() {
        return !NODES.isEmpty() || !REGIONS.isEmpty();
    }

    public static int nodeCount() {
        return NODES.size();
    }

    public static int regionCount() {
        return REGIONS.size();
    }

    public static boolean isEmpty() {
        return REGISTRY.isEmpty();
    }

    /**
     * Weighted-random pick among the types that generate in {@code dimension}; {@code null} when none apply.
     */
    @Nullable
    public static DepositType weightedRandomFor(ResourceLocation dimension, RandomSource random) {
        List<DepositType> eligible = REGISTRY.values().stream().filter(t -> t.stock() && t.generatesIn(dimension))
                .toList();
        if (eligible.isEmpty()) {
            return null;
        }
        int total = 0;
        for (DepositType t : eligible) {
            total += t.weight();
        }
        int roll = random.nextInt(total);
        for (DepositType t : eligible) {
            roll -= t.weight();
            if (roll < 0) {
                return t;
            }
        }
        return eligible.get(eligible.size() - 1);
    }

    /**
     * Built-in deposit types so the feature and drill work out of the box. Recipes for these are added in
     * {@link com.norwood.wfcore.common.data.WFRecipeTypes#addDefaultRecipes}. Packs add more via KubeJS.
     */
    public static void registerDefaults() {
        DepositType.builder(ResourceLocation.fromNamespaceAndPath("wfcore", "iron_deposit"))
                .name("wfcore.deposit.iron")
                .texture("minecraft:block/iron_ore")
                .weight(40)
                .dimension("minecraft:overworld")
                .clusterSize(2, 4)
                .register();

        DepositType.builder(ResourceLocation.fromNamespaceAndPath("wfcore", "copper_deposit"))
                .name("wfcore.deposit.copper")
                .texture("minecraft:block/copper_ore")
                .weight(40)
                .dimension("minecraft:overworld")
                .clusterSize(2, 4)
                .register();

        DepositType.builder(ResourceLocation.fromNamespaceAndPath("wfcore", "gold_deposit"))
                .name("wfcore.deposit.gold")
                .texture("minecraft:block/gold_ore")
                .weight(20)
                .dimension("minecraft:overworld")
                .clusterSize(2, 3)
                .register();

        // gt-economy alloc_params "deposits": allocation-only (EV+ hotspots), stock scatter unchanged.
        for (String[] d : ECONOMY) {
            String path = d[0];
            Material m = material(d[1]);
            DepositType.builder(ResourceLocation.fromNamespaceAndPath("wfcore", path + "_deposit"))
                    .name("wfcore.deposit." + path)
                    .texture("minecraft:block/stone")
                    .overlay("gtceu:block/material_sets/" + m.getMaterialIconSet().name + "/ore")
                    .prospectorMaterial(m.getName())
                    .weight(10)
                    .dimension("minecraft:overworld")
                    .clusterSize(2, 4)
                    .stock(false)
                    .register();
        }
    }

    /** {deposit path, gtceu material}; drilled output = that material's raw ore. */
    public static final String[][] ECONOMY = {
            { "barite", "barite" }, { "beryllium", "beryllium" }, { "blue_topaz", "blue_topaz" },
            { "ilmenite", "ilmenite" }, { "magnesite", "magnesite" }, { "molybdenite", "molybdenite" },
            { "monazite", "monazite" }, { "naquadah", "naquadah" }, { "platinum_group", "cooperite" },
            { "realgar", "realgar" }, { "scheelite", "scheelite" }, { "sphalerite", "sphalerite" },
            { "stibnite", "stibnite" }, { "tantalite", "tantalite" }, { "uraninite", "uraninite" } };

    /** GT 8 statics are Registrate entries at runtime => resolve through the registry. */
    public static Material material(String name) {
        Material m = GTRegistries.MATERIALS.get(ResourceLocation.fromNamespaceAndPath("gtceu", name));
        if (m == null) {
            throw new IllegalStateException("no gtceu material " + name);
        }
        return m;
    }
}
