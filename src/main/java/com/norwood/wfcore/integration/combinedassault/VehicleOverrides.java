package com.norwood.wfcore.integration.combinedassault;

import net.minecraft.resources.ResourceLocation;

import com.google.gson.JsonObject;
import com.wf.combinedassault.vehicle.api.VehicleCatalogue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Pack edits to CombinedAssault vehicle {@code energy_info}, applied to the def JSON on every content load.
 * {@link VehicleGate#ALL} = every vehicle not electric after its own def, applied before per-id overrides.
 */
final class VehicleOverrides {

    private record Entry(String vehicle, JsonObject energyInfo) {}

    private static final List<Entry> OVERRIDES = new CopyOnWriteArrayList<>();

    private VehicleOverrides() {}

    /** Mod construction: registration must precede load complete; entries may arrive from scripts any time later. */
    static void install() {
        VehicleCatalogue.DEF_PATCHES.register(ResourceLocation.fromNamespaceAndPath("wfcore", "energy_overrides"), 0,
                VehicleOverrides::apply);
    }

    static void add(String vehicle, JsonObject energyInfo) {
        OVERRIDES.add(new Entry(vehicle, energyInfo));
    }

    static void apply(ResourceLocation id, JsonObject def) {
        String key = id.toString();
        for (Entry o : OVERRIDES) {
            if (o.vehicle.equals(VehicleGate.ALL) && !isElectric(def)) {
                merge(def, o.energyInfo);
            }
        }
        for (Entry o : OVERRIDES) {
            if (o.vehicle.equals(key)) {
                merge(def, o.energyInfo);
            }
        }
    }

    private static boolean isElectric(JsonObject def) {
        JsonObject info = def.getAsJsonObject("energy_info");
        return info != null && info.has("energy_type") && "electric".equals(info.get("energy_type").getAsString());
    }

    private static void merge(JsonObject def, JsonObject patch) {
        JsonObject info = def.getAsJsonObject("energy_info");
        if (info == null) {
            info = new JsonObject();
            def.add("energy_info", info);
        }
        for (var e : patch.entrySet()) {
            if (e.getValue().isJsonNull()) {
                info.remove(e.getKey());
            } else if (e.getValue() instanceof JsonObject of && info.get(e.getKey()) instanceof JsonObject into) {
                of.entrySet().forEach(f -> into.add(f.getKey(), f.getValue().deepCopy()));
            } else {
                info.add(e.getKey(), e.getValue().deepCopy());
            }
        }
    }
}
