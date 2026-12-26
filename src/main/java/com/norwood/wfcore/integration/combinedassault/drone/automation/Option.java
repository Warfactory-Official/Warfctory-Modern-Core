package com.norwood.wfcore.integration.combinedassault.drone.automation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ObjLongConsumer;
import java.util.function.ToLongFunction;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;

import org.jetbrains.annotations.Nullable;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.trait.MachineTrait;
import com.wf.wflib.build.api.BlueprintFormat.BlueprintException;

/** One number a machine, trait or cover is set to. {@code min}, {@code max}: what a pasted blueprint may ask for. */
record Option<T>(String key, Class<T> of, ToLongFunction<T> get, long min, long max, ObjLongConsumer<T> set) {

    static <T> Option<T> flag(String key, Class<T> of, java.util.function.Predicate<T> get, java.util.function.BiConsumer<T, Boolean> set) {
        return new Option<>(key, of, t -> get.test(t) ? 1 : 0, 0, 1, (t, v) -> set.accept(t, v == 1));
    }

    static <T, E extends Enum<E>> Option<T> choice(String key, Class<T> of, E[] all, java.util.function.Function<T, E> get,
                                                   java.util.function.BiConsumer<T, E> set) {
        return new Option<>(key, of, t -> get.apply(t).ordinal(), 0, all.length - 1, (t, v) -> set.accept(t, all[(int) v]));
    }

    @Nullable
    @SuppressWarnings("unchecked")
    private T on(Object target) {
        if (MachineTrait.class.isAssignableFrom(of)) {
            return target instanceof MetaMachine machine ? (T) machine.getTrait((Class<? extends MachineTrait>) of) : null;
        }
        return of.isInstance(target) ? of.cast(target) : null;
    }

    private void read(Object target, CompoundTag into) {
        T t = on(target);
        if (t != null) {
            long value = get.applyAsLong(t);
            if (value >= min && value <= max) {
                into.putLong(key, value);
            }
        }
    }

    private void write(Object target, Map<String, Long> values) {
        T t = on(target);
        Long value = values.get(key);
        if (t != null && value != null) {
            set.accept(t, value);
        }
    }

    static void read(List<Option<?>> options, Object target, CompoundTag into) {
        options.forEach(option -> option.read(target, into));
    }

    /** In the order of {@code options}: some setters clamp to others. */
    static void write(List<Option<?>> options, Object target, Map<String, Long> values) {
        options.forEach(option -> option.write(target, values));
    }

    static Map<String, Long> parse(List<Option<?>> options, CompoundTag tag) throws BlueprintException {
        Map<String, Long> values = new LinkedHashMap<>();
        for (Option<?> option : options) {
            if (tag.contains(option.key)) {
                if (!(tag.get(option.key) instanceof NumericTag number) || number.getAsLong() < option.min || number.getAsLong() > option.max) {
                    throw new BlueprintException("blueprint has a bad machine setting: " + option.key);
                }
                values.put(option.key, number.getAsLong());
            }
        }
        return values;
    }
}
