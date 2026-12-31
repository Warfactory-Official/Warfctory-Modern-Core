package com.norwood.wfcore.integration.wfweight;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.DoubleSupplier;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;

import com.wf.wfweight.UltimateWeightCommon;
import com.wf.wfweight.core.WeightResolver;
import net.neoforged.fml.ModList;

/** AE2 Things disks (contents in world save, by id): mass kept until the save's amounts array is replaced. No compile dependency. */
final class DiskContents {

    private record Weighed(WeightResolver rules, double kg) {}

    private static final Map<long[], Weighed> WEIGHED = Collections.synchronizedMap(new WeakHashMap<>());

    private static final DataComponentType<?> ID;
    private static final MethodHandle MANAGER;
    private static final MethodHandle KNOWN;
    private static final MethodHandle DISK;
    private static final MethodHandle AMOUNTS;

    static {
        if (ModList.get().isLoaded("ae2things")) {
            try {
                var lookup = MethodHandles.publicLookup();
                Class<?> mod = Class.forName("io.github.projectet.ae2things.AE2Things");
                Class<?> manager = Class.forName("io.github.projectet.ae2things.util.StorageManager");
                Class<?> data = Class.forName("io.github.projectet.ae2things.util.DataStorage");
                ID = (DataComponentType<?>) mod.getField("DATA_DISK_ID").get(null);
                MANAGER = lookup.findStatic(mod, "currentStorageManager", MethodType.methodType(manager))
                        .asType(MethodType.methodType(Object.class));
                KNOWN = lookup.findVirtual(manager, "hasUUID", MethodType.methodType(boolean.class, UUID.class))
                        .asType(MethodType.methodType(boolean.class, Object.class, UUID.class));
                DISK = lookup.findVirtual(manager, "getOrCreateDisk", MethodType.methodType(data, UUID.class))
                        .asType(MethodType.methodType(Object.class, Object.class, UUID.class));
                AMOUNTS = lookup.findGetter(data, "stackAmounts", long[].class)
                        .asType(MethodType.methodType(long[].class, Object.class));
            } catch (ReflectiveOperationException mismatch) {
                throw new IllegalStateException("AE2 Things API mismatch", mismatch);
            }
        } else {
            ID = null;
            MANAGER = null;
            KNOWN = null;
            DISK = null;
            AMOUNTS = null;
        }
    }

    private DiskContents() {}

    static boolean is(ItemStack stack) {
        return ID != null && stack.has(ID);
    }

    /** 0 on a client of a remote server: contents are not synced. */
    static double kilograms(ItemStack disk, DoubleSupplier weigh) {
        long[] amounts;
        try {
            Object manager = (Object) MANAGER.invokeExact();
            UUID id = (UUID) disk.get(ID);
            if (manager == null || !(boolean) KNOWN.invokeExact(manager, id)) {
                return 0;
            }
            Object data = (Object) DISK.invokeExact(manager, id);
            amounts = (long[]) AMOUNTS.invokeExact(data);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
        WeightResolver rules = UltimateWeightCommon.bootstrap().resolver();
        Weighed known = WEIGHED.get(amounts);
        if (known == null || known.rules() != rules) {
            known = new Weighed(rules, weigh.getAsDouble());
            WEIGHED.put(amounts, known);
        }
        return known.kg();
    }
}
