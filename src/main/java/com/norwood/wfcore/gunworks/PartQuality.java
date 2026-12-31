package com.norwood.wfcore.gunworks;

import java.util.List;
import java.util.function.ToDoubleFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.content.Content;

/** Quality of a gun part = the wear points it starts with. */
public final class PartQuality {

    private static final ResourceLocation POINTS = ResourceLocation.fromNamespaceAndPath("mineassault", "dp"),
            BUILT_FROM = ResourceLocation.fromNamespaceAndPath("mineassault", "built_from");
    private static final float FULL = 100;
    private static final Pattern BARREL = Pattern.compile("part/(.+)/barrel/[^/]+"), PART = Pattern.compile("part/(.+)/[^/]+");

    private PartQuality() {}

    /** What one calibration covers: every part of a gun family, else the item alone. */
    public static String setup(ItemStack made) {
        return setup(BuiltInRegistries.ITEM.getKey(made.getItem()));
    }

    static String setup(ResourceLocation id) {
        for (Pattern pattern : new Pattern[] { BARREL, PART }) {
            Matcher match = pattern.matcher(id.getPath());
            if (match.matches()) {
                return id.getNamespace() + ":part/" + match.group(1);
            }
        }
        return id.toString();
    }

    public static boolean isPart(ItemStack made) {
        return PART.matcher(BuiltInRegistries.ITEM.getKey(made.getItem()).getPath()).matches();
    }

    /** @param quality 0 .. 1 */
    @SuppressWarnings("unchecked")
    public static ItemStack stamp(ItemStack made, float quality) {
        ItemStack stamped = made.copy();
        if (isPart(made)) {
            BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(POINTS)
                    .ifPresent(type -> stamped.set((DataComponentType<Float>) type, (float) Math.round(FULL * quality)));
        }
        return stamped;
    }

    /** Gun parts among the outputs come out at {@code quality}. */
    public static GTRecipe stamped(GTRecipe recipe, ToDoubleFunction<ItemStack> quality) {
        GTRecipe stamped = recipe.copy();
        stamped.outputs.computeIfPresent(ItemRecipeCapability.CAP, (cap, contents) -> contents.stream().map(content -> {
            ItemStack[] items = ((SizedIngredient) content.content()).getItems();
            return items.length == 0 || !isPart(items[0]) ? content :
                    new Content(RecipeHelper.makeSizedIngredient(stamp(items[0], (float) quality.applyAsDouble(items[0]))), content.chance(), content.maxChance());
        }).toList());
        return stamped;
    }

    /** The gun made keeps {@code parts}: MineAssault fits them, wear and all. */
    @SuppressWarnings("unchecked")
    public static GTRecipe built(GTRecipe recipe, List<ItemStack> parts) {
        var type = BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(BUILT_FROM);
        if (parts.isEmpty() || type.isEmpty()) {
            return recipe;
        }
        GTRecipe built = recipe.copy();
        built.outputs.computeIfPresent(ItemRecipeCapability.CAP, (cap, contents) -> contents.stream().map(content -> {
            ItemStack[] items = ((SizedIngredient) content.content()).getItems();
            if (items.length == 0 || items[0].getMaxStackSize() > 1) {
                return content;
            }
            ItemStack gun = items[0].copy();
            gun.set((DataComponentType<ItemContainerContents>) type.get(), ItemContainerContents.fromItems(parts));
            return new Content(RecipeHelper.makeSizedIngredient(gun), content.chance(), content.maxChance());
        }).toList());
        return built;
    }

    /** Mean of the parts a gun was built from, 0 .. 1; 1 without any. */
    public static float ofBuilt(ItemStack gun) {
        return BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(BUILT_FROM)
                .map(type -> gun.get(type) instanceof ItemContainerContents parts ?
                        (float) parts.nonEmptyStream().mapToDouble(PartQuality::of).average().orElse(1) : 1F).orElse(1F);
    }

    private static float of(ItemStack part) {
        return BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(POINTS).map(type -> part.get(type) instanceof Float points ? points / FULL : 1F).orElse(1F);
    }
}
