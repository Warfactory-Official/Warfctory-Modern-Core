package com.norwood.wfcore.integration.combinedassault.drone.automation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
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

import com.gregtechceu.gtceu.api.cover.filter.CompositeFilter;
import com.gregtechceu.gtceu.api.cover.filter.Filter;
import com.gregtechceu.gtceu.api.cover.filter.Filters;
import com.gregtechceu.gtceu.api.cover.filter.SimpleFluidFilter;
import com.gregtechceu.gtceu.api.cover.filter.SimpleItemFilter;
import com.gregtechceu.gtceu.api.cover.filter.SmartItemFilter;
import com.gregtechceu.gtceu.api.cover.filter.TagFilter;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.wf.wflib.build.api.BlueprintFormat.BlueprintException;

/**
 * A filter item and what it is set to. Matches lose their components.
 * {@code parts}: the filter items a composite holds, one per slot, null where empty.
 */
record FilterSettings(Item item, boolean black, boolean loose, List<ItemStack> items, List<FluidStack> fluids, String tags, int smart,
                      List<FilterSettings> parts) {

    /** Composites within composites; one deeper comes out unset. */
    static final int NESTING = 3;
    private static final int SLOTS = 9;
    private static final int TAGS = 512;

    static boolean is(Item item) {
        return Filters.isValidFilter(ItemStack.class, item) || Filters.isValidFilter(FluidStack.class, item);
    }

    static CompoundTag read(ItemStack stack) {
        return read(stack, 0);
    }

    private static CompoundTag read(ItemStack stack, int nesting) {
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
            case CompositeFilter<?> composite when nesting < NESTING -> parts(tag, composite.getFilters(), nesting);
            default -> {}
        }
        return tag;
    }

    private static void parts(CompoundTag tag, Filter<?>[] filters, int nesting) {
        ListTag list = new ListTag();
        int used = 0;
        for (Filter<?> part : filters) {
            list.add(part == null ? new CompoundTag() : read(part.getFilterItemStack(), nesting + 1));
            used = part == null ? used : list.size();
        }
        while (list.size() > used) {
            list.removeLast();
        }
        if (used > 0) {
            tag.put("parts", list);
        }
    }

    private static void matches(CompoundTag tag, boolean black, boolean loose, List<String> matches) {
        tag.putBoolean("black", black);
        tag.putBoolean("loose", loose);
        ListTag list = new ListTag();
        matches.forEach(match -> list.add(StringTag.valueOf(match)));
        tag.put("match", list);
    }

    static FilterSettings parse(CompoundTag tag) throws BlueprintException {
        return parse(tag, 0);
    }

    private static FilterSettings parse(CompoundTag tag, int nesting) throws BlueprintException {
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
        ListTag held = tag.getList("parts", Tag.TAG_COMPOUND);
        boolean composite = item == GTItems.COMPOSITE_ITEM_FILTER.get() || item == GTItems.COMPOSITE_FLUID_FILTER.get();
        if (!held.isEmpty() && (!composite || nesting >= NESTING || held.size() > SLOTS)) {
            throw new BlueprintException("blueprint has a bad filter");
        }
        List<FilterSettings> parts = new ArrayList<>();
        for (int i = 0; i < held.size(); i++) {
            CompoundTag its = held.getCompound(i);
            FilterSettings part = its.isEmpty() ? null : parse(its, nesting + 1);
            if (part != null && !Filters.isValidFilter(solid ? ItemStack.class : FluidStack.class, part.item())) {
                throw new BlueprintException("blueprint has a bad filter");
            }
            parts.add(part);
        }
        return new FilterSettings(item, tag.getBoolean("black"), tag.getBoolean("loose"), items, fluids, tags, smart, parts);
    }

    /** This filter and every filter inside it. */
    List<Item> cost() {
        List<Item> out = new ArrayList<>();
        out.add(item);
        for (FilterSettings part : parts) {
            if (part != null) {
                out.addAll(part.cost());
            }
        }
        return out;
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
            case CompositeFilter<?> composite when !parts.isEmpty() -> {
                List<ItemStack> slots = new ArrayList<>(Collections.nCopies(SLOTS, ItemStack.EMPTY));
                for (int i = 0; i < parts.size(); i++) {
                    if (parts.get(i) != null) {
                        slots.set(i, parts.get(i).stack());
                    }
                }
                if (fluids.isEmpty()) {
                    stack.set(GTDataComponents.COMPOSITE_ITEM_FILTER, new CompositeFilter<>(slots, ItemStack.class));
                } else {
                    stack.set(GTDataComponents.COMPOSITE_FLUID_FILTER, new CompositeFilter<>(slots, FluidStack.class));
                }
            }
            default -> {}
        }
        return stack;
    }
}
