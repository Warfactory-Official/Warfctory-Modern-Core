package com.norwood.wfcore.gunworks;

import java.util.List;
import java.util.stream.Stream;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import com.gregtechceu.gtceu.api.recipe.lookup.ingredient.AbstractMapIngredient;
import com.gregtechceu.gtceu.api.recipe.lookup.ingredient.MapIngredientTypeManager;
import com.mojang.serialization.MapCodec;
import com.norwood.wfcore.WFCore;
import com.tterrag.registrate.util.entry.RegistryEntry;

/**
 * Stamping die of one shape, {@code {"type": "wfcore:die", "shape": ..}}. Component ingredients FORBIDDEN here: once through JSON,
 * GregTech's recipe lookup no longer finds them.
 */
public record DieIngredient(ResourceLocation shape) implements ICustomIngredient {

    public static final MapCodec<DieIngredient> CODEC = ResourceLocation.CODEC.fieldOf("shape").xmap(DieIngredient::new, DieIngredient::shape);
    private static RegistryEntry<IngredientType<?>, IngredientType<DieIngredient>> type;

    public static void init() {
        type = WFCore.WF_MACHINES.simple("die", NeoForgeRegistries.Keys.INGREDIENT_TYPES, () -> new IngredientType<>(CODEC));
    }

    public static void registerLookup() {
        MapIngredientTypeManager.registerMapIngredient(DieIngredient.class, die -> List.of(new Key(die.shape)));
        MapIngredientTypeManager.registerMapIngredient(ItemStack.class, stack -> {
            ResourceLocation shape = StampDieItem.shape(stack);
            return shape == null ? List.of() : List.of(new Key(shape));
        });
    }

    public static Ingredient of(ResourceLocation shape) {
        return new DieIngredient(shape).toVanilla();
    }

    @Override
    public boolean test(ItemStack stack) {
        return shape.equals(StampDieItem.shape(stack));
    }

    @Override
    public Stream<ItemStack> getItems() {
        return Stream.of(StampDieItem.of(shape));
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public IngredientType<?> getType() {
        return type.get();
    }

    private static final class Key extends AbstractMapIngredient {

        private final ResourceLocation shape;

        private Key(ResourceLocation shape) {
            this.shape = shape;
        }

        @Override
        protected int hash() {
            return shape.hashCode();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && shape.equals(key.shape);
        }
    }
}
