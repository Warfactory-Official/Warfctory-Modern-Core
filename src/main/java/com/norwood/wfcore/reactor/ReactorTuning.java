package com.norwood.wfcore.reactor;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every number of one reactor type, open to scripts. Declare settings and fuel columns as static fields, read them each
 * use: {@code Setting#get} is a field read.
 */
public final class ReactorTuning {

    /** One number of the reactor. */
    public static final class Setting {

        private volatile double value;

        private Setting(double value) {
            this.value = value;
        }

        public double get() {
            return value;
        }

        public int asInt() {
            return (int) Math.round(value);
        }
    }

    /** One number every fuel of the reactor has. */
    public record Column(String name, int index, double fallback) {}

    /** Any item, with this reactor's fuel numbers. */
    public static final class Fuel {

        public final ResourceLocation item;
        private volatile double[] values;
        @Nullable
        private volatile ResourceLocation spent;

        private Fuel(ResourceLocation item) {
            this.item = item;
            this.values = new double[0];
        }

        public double get(Column column) {
            double[] row = values;
            double value = column.index < row.length ? row[column.index] : Double.NaN;
            return Double.isNaN(value) ? column.fallback : value;
        }

        public Fuel with(Column column, double value) {
            double[] row = values;
            double[] next = new double[Math.max(row.length, column.index + 1)];
            Arrays.fill(next, Double.NaN);
            System.arraycopy(row, 0, next, 0, row.length);
            next[column.index] = value;
            values = next;
            return this;
        }

        /** What a used-up item turns into. */
        public Fuel spent(ResourceLocation item) {
            spent = item;
            return this;
        }

        public ItemStack spentStack() {
            ResourceLocation id = spent;
            return id == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow());
        }
    }

    /** A fuel whose item is a bucket. */
    public record FluidFuel(Fluid fluid, Fuel row) {}

    private static final Map<String, ReactorTuning> ALL = new LinkedHashMap<>();
    private static final List<Runnable> PENDING = new ArrayList<>();
    private static boolean applied;

    public final String name;
    private final Map<String, Setting> settings = new LinkedHashMap<>();
    private final Map<String, Column> columns = new LinkedHashMap<>();
    private final Map<ResourceLocation, Fuel> fuels = new LinkedHashMap<>();
    private volatile Map<Item, Fuel> byItem = Map.of();
    private volatile List<FluidFuel> byFluid = List.of();

    private ReactorTuning(String name) {
        this.name = name;
    }

    /** Declares the tuning of a reactor; once per name. */
    public static synchronized ReactorTuning create(String name) {
        ReactorTuning tuning = new ReactorTuning(name);
        if (ALL.putIfAbsent(name, tuning) != null) throw new IllegalStateException("Reactor declared twice: " + name);
        return tuning;
    }

    /** The reactor scripts call {@code name}. */
    public static synchronized ReactorTuning byName(String name) {
        return known(ALL, name, "reactor");
    }

    /** Runs {@code change} once all reactors and items exist; at once if they already do. */
    public static synchronized void enqueue(Runnable change) {
        if (applied) {
            change.run();
        } else {
            PENDING.add(change);
        }
    }

    static synchronized void apply() {
        applied = true;
        PENDING.forEach(Runnable::run);
        PENDING.clear();
        ALL.values().forEach(ReactorTuning::index);
    }

    /** Declares a setting with its default. */
    public Setting setting(String key, double value) {
        Setting setting = new Setting(value);
        if (settings.putIfAbsent(key, setting) != null) throw new IllegalStateException(name + ": setting declared twice: " + key);
        return setting;
    }

    /** Declares a fuel column with the value fuels have unless they say otherwise. */
    public Column column(String key, double fallback) {
        Column column = new Column(key, columns.size(), fallback);
        if (columns.putIfAbsent(key, column) != null) throw new IllegalStateException(name + ": column declared twice: " + key);
        return column;
    }

    /** The fuel row of {@code item}, made if absent. */
    public synchronized Fuel addFuel(ResourceLocation item) {
        return fuels.computeIfAbsent(item, Fuel::new);
    }

    /** Fuel row of what {@code stack} holds, or null when this reactor does not burn it. */
    @Nullable
    public Fuel fuel(ItemStack stack) {
        return byItem.get(stack.getItem());
    }

    public Collection<Fuel> fuels() {
        return Collections.unmodifiableCollection(byItem.values());
    }

    /** Fuels given by their bucket, in the order declared; the same list until a script changes a fuel. */
    public List<FluidFuel> fluidFuels() {
        return byFluid;
    }

    public void set(String key, double value) {
        known(settings, key, name + " setting").value = value;
    }

    public void setFuel(ResourceLocation item, String key, double value) {
        addFuel(item).with(known(columns, key, name + " fuel column"), value);
        reindex();
    }

    public void setSpent(ResourceLocation item, ResourceLocation spent) {
        addFuel(item).spent(spent);
        reindex();
    }

    public synchronized void removeFuel(ResourceLocation item) {
        if (fuels.remove(item) == null) throw new IllegalArgumentException(name + " has no fuel " + item);
        reindex();
    }

    /** Setting names with their current values. */
    public synchronized Map<String, Double> settings() {
        Map<String, Double> out = new LinkedHashMap<>();
        settings.forEach((key, setting) -> out.put(key, setting.value));
        return out;
    }

    private void reindex() {
        if (applied) index();
    }

    private synchronized void index() {
        Map<Item, Fuel> next = new LinkedHashMap<>();
        fuels.forEach((id, fuel) -> next.put(BuiltInRegistries.ITEM.getOptional(id)
                .orElseThrow(() -> new IllegalArgumentException(name + " fuel is not an item: " + id)), fuel));
        byItem = next;
        List<FluidFuel> fluids = new ArrayList<>();
        next.forEach((item, fuel) -> {
            if (item instanceof BucketItem bucket) fluids.add(new FluidFuel(bucket.content, fuel));
        });
        byFluid = Collections.unmodifiableList(fluids);
    }

    private static <T> T known(Map<String, T> map, String key, String kind) {
        T value = map.get(key);
        if (value == null) throw new IllegalArgumentException("No " + kind + " '" + key + "', only " + map.keySet());
        return value;
    }
}
