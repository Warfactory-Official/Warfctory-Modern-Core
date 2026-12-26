package com.norwood.wfcore.integration.combinedassault.drone.automation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

import org.jetbrains.annotations.Nullable;

import com.gregtechceu.gtceu.api.cover.filter.Filter;
import com.gregtechceu.gtceu.api.cover.filter.Filters;
import com.gregtechceu.gtceu.api.cover.filter.SimpleFluidFilter;
import com.gregtechceu.gtceu.api.cover.filter.SimpleItemFilter;
import com.gregtechceu.gtceu.api.cover.filter.SmartItemFilter;
import com.gregtechceu.gtceu.api.cover.filter.TagFilter;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.wf.wflib.build.api.BlueprintFormat.BlueprintException;

/**
 * A filter item and what it is set to. Matches lose their components.
 * TODO composite filters come out unset.
 */
record FilterSettings(Item item, boolean black, boolean loose, List<ItemStack> items, List<FluidStack> fluids, String tags, int smart) {

    private static final int SLOTS = 9;
    private static final int TAGS = 512;

    static boolean is(Item item) {
        return Filters.isValidFilter(ItemStack.class, item) || Filters.isValidFilter(FluidStack.class, item);
    }

    static CompoundTag read(ItemStack stack) {
        CompoundTag tag = new CompoundTag();
        tag.putString("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        if (!is(stack.getItem())) {
            return tag;
        }
        Filter<?> filter = Filters.isValidFilter(ItemStack.class, stack.getItem()) ? Filters.loadItemFilter(stack.copy()) : Filters.loadFluidFilter(stack.copy());
        switch (filter) {
            case SimpleItemFilter simple -> matches(tag, simple.isBlackList(), simple.isIgnoreNbt(), Arrays.stream(simple.getMatches())
                    .map(match -> match.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(match.getItem()) + " " + match.getCount()).toList());
            case SimpleFluidFilter simple -> matches(tag, simple.isBlackList(), simple.isIgnoreNbt(), Arrays.stream(simple.getMatches())
                    .map(match -> match.isEmpty() ? "" : BuiltInRegistries.FLUID.getKey(match.getFluid()) + " " + match.getAmount()).toList());
            case TagFilter<?, ?> expression -> tag.putString("tags", expression.getFilterString());
            case SmartItemFilter smart -> tag.putInt("smart", smart.getFilterMode().ordinal());
            default -> {}
        }
        return tag;
    }

    private static void matches(CompoundTag tag, boolean black, boolean loose, List<String> matches) {
        tag.putBoolean("black", black);
        tag.putBoolean("loose", loose);
        ListTag list = new ListTag();
        matches.forEach(match -> list.add(StringTag.valueOf(match)));
        tag.put("match", list);
    }

    static FilterSettings parse(CompoundTag tag) throws BlueprintException {
        Item item = CoverSettings.item(tag);
        boolean solid = Filters.isValidFilter(ItemStack.class, item);
        if (!is(item)) {
            throw new BlueprintException("blueprint has no filter where one belongs: " + item);
        }
        ListTag matches = tag.getList("match", Tag.TAG_STRING);
        List<ItemStack> items = new ArrayList<>();
        List<FluidStack> fluids = new ArrayList<>();
        for (int i = 0; i < SLOTS; i++) {
            String match = i < matches.size() ? matches.getString(i) : "";
            if (solid) {
                Item wanted = match.isEmpty() ? null : find(BuiltInRegistries.ITEM, match);
                items.add(wanted == null ? ItemStack.EMPTY : new ItemStack(wanted, amount(match)));
            } else {
                var wanted = match.isEmpty() ? null : find(BuiltInRegistries.FLUID, match);
                fluids.add(wanted == null ? FluidStack.EMPTY : new FluidStack(wanted, amount(match)));
            }
        }
        String tags = tag.getString("tags");
        int smart = tag.getInt("smart");
        if (matches.size() > SLOTS || tags.length() > TAGS || smart < 0 || smart >= SmartItemFilter.SmartFilteringMode.values().length) {
            throw new BlueprintException("blueprint has a bad filter");
        }
        return new FilterSettings(item, tag.getBoolean("black"), tag.getBoolean("loose"), items, fluids, tags, smart);
    }

    @Nullable
    private static <T> T find(Registry<T> registry, String match) {
        ResourceLocation id = ResourceLocation.tryParse(match.substring(0, Math.max(0, match.indexOf(' '))));
        return id == null ? null : registry.getOptional(id).orElse(null);
    }

    private static int amount(String match) throws BlueprintException {
        try {
            return Math.max(1, Integer.parseInt(match.substring(match.indexOf(' ') + 1)));
        } catch (NumberFormatException e) {
            throw new BlueprintException("blueprint has a bad filter");
        }
    }

    /** Its constructor is not public. */
    private SimpleFluidFilter fluidFilter() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("is_blacklist", black);
        tag.putBoolean("ignore_components", loose);
        tag.put("matches", FluidStack.OPTIONAL_CODEC.listOf().encodeStart(NbtOps.INSTANCE, fluids).getOrThrow());
        return SimpleFluidFilter.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
    }

    /** One filter, set. */
    ItemStack stack() {
        ItemStack stack = new ItemStack(item);
        Filter<?> filter = fluids.isEmpty() ? Filters.loadItemFilter(stack) : Filters.loadFluidFilter(stack);
        switch (filter) {
            case SimpleItemFilter simple -> stack.set(GTDataComponents.SIMPLE_ITEM_FILTER, new SimpleItemFilter(black, loose, items));
            case SimpleFluidFilter simple -> stack.set(GTDataComponents.SIMPLE_FLUID_FILTER, fluidFilter());
            case TagFilter<?, ?> expression -> expression.setFilterString(tags);
            case SmartItemFilter smartFilter -> stack.set(GTDataComponents.SMART_ITEM_FILTER,
                    new SmartItemFilter(SmartItemFilter.SmartFilteringMode.values()[smart]));
            default -> {}
        }
        return stack;
    }
}
