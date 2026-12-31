package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import com.wf.wflib.drone.api.DroneModels;

/**
 * A port's drone at work on an assembly site, out of the world meanwhile.
 *
 * @param stock its item, as {@code DroneEntity.stock}
 * @param home  deck it goes back to
 * @param from  where it was taken over
 * @param since game time of that
 */
public record LentDrone(UUID id, ResourceLocation model, CompoundTag stock, double charge, Vec3 home, Vec3 from, long since) {

    private static final String LIST = "Drones";

    public double width() {
        return DroneModels.dimensions(model).x;
    }

    static CompoundTag save(List<LentDrone> drones) {
        ListTag list = new ListTag();
        for (LentDrone drone : drones) {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("Id", drone.id);
            tag.putString("Model", drone.model.toString());
            tag.put("Stock", drone.stock);
            tag.putDouble("Charge", drone.charge);
            put(tag, "Home", drone.home);
            put(tag, "From", drone.from);
            tag.putLong("Since", drone.since);
            list.add(tag);
        }
        CompoundTag all = new CompoundTag();
        all.put(LIST, list);
        return all;
    }

    static List<LentDrone> load(CompoundTag all) {
        List<LentDrone> drones = new ArrayList<>();
        for (Tag one : all.getList(LIST, Tag.TAG_COMPOUND)) {
            CompoundTag tag = (CompoundTag) one;
            drones.add(new LentDrone(tag.getUUID("Id"), DroneModels.parse(tag.getString("Model")), tag.getCompound("Stock"), tag.getDouble("Charge"),
                    get(tag, "Home"), get(tag, "From"), tag.getLong("Since")));
        }
        return List.copyOf(drones);
    }

    private static void put(CompoundTag tag, String key, Vec3 at) {
        tag.putLongArray(key, new long[]{Double.doubleToLongBits(at.x), Double.doubleToLongBits(at.y), Double.doubleToLongBits(at.z)});
    }

    private static Vec3 get(CompoundTag tag, String key) {
        long[] at = tag.getLongArray(key);
        return new Vec3(Double.longBitsToDouble(at[0]), Double.longBitsToDouble(at[1]), Double.longBitsToDouble(at[2]));
    }
}
