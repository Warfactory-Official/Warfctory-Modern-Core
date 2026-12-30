package com.norwood.wfcore.screen;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import com.gregtechceu.gtceu.api.machine.MetaMachine;

import org.jetbrains.annotations.Nullable;

/** Screen pages of machines that are no {@link ScreenSource} themselves. */
public final class MachineScreens {

    private static final Map<Class<?>, Function<MetaMachine, ScreenSource>> PAGES = new ConcurrentHashMap<>();

    private MachineScreens() {}

    public static <M extends MetaMachine> void register(Class<M> type, Function<M, ScreenSource> page) {
        PAGES.put(type, machine -> page.apply(type.cast(machine)));
    }

    public static boolean has(@Nullable MetaMachine machine) {
        return machine instanceof ScreenSource || machine != null && PAGES.containsKey(machine.getClass());
    }

    /** The machine itself or a new page of it; keep it. Null = it has none. */
    @Nullable
    public static ScreenSource of(MetaMachine machine) {
        if (machine instanceof ScreenSource source) return source;
        Function<MetaMachine, ScreenSource> page = PAGES.get(machine.getClass());
        return page == null ? null : page.apply(machine);
    }
}
