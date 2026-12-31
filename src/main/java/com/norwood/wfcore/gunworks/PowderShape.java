package com.norwood.wfcore.gunworks;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconType;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.registry.registrate.entry.TagPrefixEntry;
import com.norwood.wfcore.WFCore;

import org.jetbrains.annotations.Nullable;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** Shapes powder is pressed into; only what a die lets go of straight up. */
public enum PowderShape {

    BILLET("Billet", TagPrefix.ingot, 1, 1),
    PLATE("Plate", TagPrefix.plate, 1, 1),
    ROD("Rod", TagPrefix.rod, 1, 2),
    RING("Ring", TagPrefix.ring, 1, 4),
    ROUND("Round", TagPrefix.round, 1, 9),
    SMALL_GEAR("Small Gear", TagPrefix.gearSmall, 1, 1),
    GEAR("Gear", TagPrefix.gear, 4, 1);

    /** Materials that come as compacts. Read when items register; packs add theirs from a startup script. */
    public static final Set<ResourceLocation> POWDERS = new HashSet<>(Set.of(GTCEu.id("bronze"), WFCore.id("tungsten_heavy_alloy"), GTCEu.id("tungsten_carbide")));

    /** One dust of powder, sagged in the furnace. */
    public static TagPrefixEntry slumped;

    public final String id = name().toLowerCase(Locale.ROOT);
    /** Dust in, pieces out, of one pressing. */
    public final int dust, pieces;
    private final String lang;
    private final TagPrefixEntry part;
    private TagPrefixEntry compact;

    PowderShape(String lang, TagPrefixEntry part, int dust, int pieces) {
        this.lang = lang;
        this.part = part;
        this.dust = dust;
        this.pieces = pieces;
    }

    public static void init() {
        for (PowderShape shape : values()) {
            shape.compact = WF_MACHINES.tagPrefix(shape.id + "_compact")
                    .idPattern("%s_" + shape.id + "_compact")
                    .lang("%s " + shape.lang + " Compact")
                    .defaultTagPath("compacts/" + shape.id + "/%s")
                    .materialAmount(GTValues.M * shape.dust / shape.pieces)
                    .materialIconType(new MaterialIconType("compact_" + shape.id))
                    .unificationEnabled(true)
                    .generateItem(true)
                    .generationCondition(material -> POWDERS.contains(material.getResourceLocation()) && shape.part.doGenerateItem(material))
                    .register();
        }
        slumped = WF_MACHINES.tagPrefix("slumped")
                .idPattern("slumped_%s")
                .lang("Slumped %s")
                .defaultTagPath("slumped/%s")
                .materialAmount(GTValues.M)
                .materialIconType(new MaterialIconType("slumped"))
                .unificationEnabled(true)
                .generateItem(true)
                .generationCondition(material -> POWDERS.contains(material.getResourceLocation()))
                .register();
    }

    public ResourceLocation key() {
        return WFCore.id(id);
    }

    public Component title() {
        return Component.translatable("wfcore.die.shape." + id);
    }

    @Nullable
    public static PowderShape of(ResourceLocation key) {
        for (PowderShape shape : values()) {
            if (shape.key().equals(key)) {
                return shape;
            }
        }
        return null;
    }

    public boolean fits(Material material) {
        return compact.doGenerateItem(material);
    }

    public ItemStack compact(Material material) {
        return ChemicalHelper.get(compact.get(), material, pieces);
    }

    public ItemStack part(Material material) {
        return ChemicalHelper.get(part.get(), material, pieces);
    }

    public ItemStack slumped(Material material) {
        return ChemicalHelper.get(slumped.get(), material, dust);
    }

    public static boolean isCompact(ItemStack stack) {
        return ofCompact(stack) != null;
    }

    @Nullable
    public static PowderShape ofCompact(ItemStack stack) {
        TagPrefix prefix = ChemicalHelper.getPrefix(stack.getItem());
        for (PowderShape shape : values()) {
            if (shape.compact.get() == prefix) {
                return shape;
            }
        }
        return null;
    }
}
