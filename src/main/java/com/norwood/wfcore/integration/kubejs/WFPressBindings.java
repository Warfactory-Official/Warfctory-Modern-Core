package com.norwood.wfcore.integration.kubejs;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.norwood.wfcore.gunworks.DieIngredient;
import com.norwood.wfcore.gunworks.PartQuality;
import com.norwood.wfcore.gunworks.PowderShape;
import com.norwood.wfcore.gunworks.StampDieItem;

/**
 * KubeJS binding {@code WFPress}. Every {@code stamping_press} recipe names its die:
 *
 * <pre>{@code
 * event.recipes.wfcore.stamping_press('wf2:ar15_trigger')
 *     .notConsumableItem(WFPress.dieFor('ma_parts:part/ar15/trigger_group'))
 *     .itemInputs('2x gtceu:steel_plate')
 *     .itemOutputs('4x ma_parts:part/ar15/trigger_group')
 * }</pre>
 */
public class WFPressBindings {

    /** One pressing of one shape; counts included. */
    public record Pressing(String shape, SizedIngredient die, ItemStack dust, ItemStack compact, ItemStack part, ItemStack slumped) {}

    /** Startup scripts only, client and server alike: gives {@code material} its compacts and slumped lump. */
    public void powder(ResourceLocation material) {
        PowderShape.POWDERS.add(material);
    }

    /** The item, to make or to give. */
    public ItemStack die(ResourceLocation shape) {
        return StampDieItem.of(shape);
    }

    /** As a recipe input. */
    public SizedIngredient dieInput(ResourceLocation shape) {
        return new SizedIngredient(DieIngredient.of(shape), 1);
    }

    /** Recipe input: die set of the gun family {@code part} belongs to. */
    public SizedIngredient dieFor(ItemStack part) {
        return dieInput(ResourceLocation.parse(PartQuality.setup(part)));
    }

    /** Ids of the powder shapes, for {@link #die}. */
    public List<String> shapes() {
        List<String> shapes = new ArrayList<>();
        for (PowderShape shape : PowderShape.values()) {
            shapes.add(shape.key().toString());
        }
        return shapes;
    }

    /** Every shape {@code material} can be pressed into. */
    public List<Pressing> pressings(ResourceLocation material) {
        Material powder = GTRegistries.MATERIALS.get(material);
        List<Pressing> pressings = new ArrayList<>();
        for (PowderShape shape : PowderShape.values()) {
            if (shape.fits(powder)) {
                pressings.add(new Pressing(shape.id, dieInput(shape.key()), ChemicalHelper.get(TagPrefix.dust.get(), powder, shape.dust),
                        shape.compact(powder), shape.part(powder), shape.slumped(powder)));
            }
        }
        if (pressings.isEmpty()) {
            throw new IllegalArgumentException(material + " is not pressed from powder");
        }
        return pressings;
    }
}
