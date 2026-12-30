package com.norwood.wfcore.reactor;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** NTM's radiation on every item form of GregTech's materials, RAD/s per ingot. */
final class MaterialRadiation {

    private static final ReactorTuning TUNING = ReactorTuning.create("material_radiation");
    private static final ReactorTuning.Setting DUST = TUNING.setting("dust_factor", 3);

    /** @param ntm NTM has the material itself: its dust and ore rules apply */
    private record Row(Supplier<MaterialRegistryEntry> material, ReactorTuning.Setting rad, boolean ntm) {}

    private static final List<Row> ROWS = new ArrayList<>();

    static {
        row("uraninite", () -> GTMaterials.Uraninite, 0.35);
        row("uranium_238", () -> GTMaterials.Uranium238, 0.25);
        row("uranium_235", () -> GTMaterials.Uranium235, 1);
        row("thorium", () -> GTMaterials.Thorium, 0.1);
        row("plutonium_239", () -> GTMaterials.Plutonium239, 5);
        row("plutonium_241", () -> GTMaterials.Plutonium241, 25);
        row("americium", () -> GTMaterials.Americium, 8.5);
        row("neptunium", () -> GTMaterials.Neptunium, 2.5);
        row("polonium", () -> GTMaterials.Polonium, 75);
        row("radium", () -> GTMaterials.Radium, 7.5);
        row("technetium", () -> GTMaterials.Technetium, 2.75);
        row("actinium", () -> GTMaterials.Actinium, 30);
        ROWS.add(new Row(() -> GTMaterials.Naquadah, TUNING.setting("naquadah", 0.35), false));
        ROWS.add(new Row(() -> GTMaterials.NaquadahEnriched, TUNING.setting("enriched_naquadah", 1), false));
        ROWS.add(new Row(() -> GTMaterials.Naquadria, TUNING.setting("naquadria", 5), false));
    }

    private MaterialRadiation() {}

    static void init() {}

    private static void row(String name, Supplier<MaterialRegistryEntry> material, double rad) {
        ROWS.add(new Row(material, TUNING.setting(name, rad), true));
    }

    static void commonSetup() {
        Set<TagPrefix> dusts = Set.of(TagPrefix.dust.get(), TagPrefix.dustSmall.get(), TagPrefix.dustTiny.get(), TagPrefix.dustImpure.get(), TagPrefix.dustPure.get());
        Map<Material, Row> rows = new IdentityHashMap<>();
        for (Row row : ROWS) rows.put(row.material().get().get(), row);
        for (Item item : BuiltInRegistries.ITEM) {
            var entry = ChemicalHelper.getMaterialEntry(item);
            if (entry == null) continue;
            Row row = rows.get(entry.material());
            if (row == null) continue;
            long amount = entry.tagPrefix().getMaterialAmount(entry.material());
            double ingots = amount > 0 ? (double) amount / GTValues.M : !row.ntm() ? 0 : entry.tagPrefix() == TagPrefix.rawOreBlock.get() ? 9 : 1;
            double rad = row.rad().get() * ingots * (row.ntm() && dusts.contains(entry.tagPrefix()) ? DUST.get() : 1);
            if (rad > 0) ReactorContent.radioactive(item, rad);
        }
    }
}
