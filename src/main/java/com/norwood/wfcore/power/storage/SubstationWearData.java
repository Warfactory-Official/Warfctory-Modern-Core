package com.norwood.wfcore.power.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import com.norwood.wfcore.common.world.LevelSavedCache;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Substation wear by controller position, so that breaking and replacing the controller does not undo it. */
public final class SubstationWearData extends SavedData {

    private static final String NAME = "wfcore_substation_wear";
    private static final SavedData.Factory<SubstationWearData> FACTORY = new SavedData.Factory<>(SubstationWearData::new,
            SubstationWearData::load);
    private static final LevelSavedCache<SubstationWearData> CACHE = LevelSavedCache.perLevel(NAME, FACTORY);

    private final Map<Long, Map<String, BatteryWear>> sites = new ConcurrentHashMap<>();

    public static SubstationWearData get(ServerLevel level) {
        return CACHE.get(level);
    }

    /** The live wear of the substation at {@code pos}; call {@link #setDirty()} after changing it. */
    public Map<String, BatteryWear> site(BlockPos pos) {
        return sites.computeIfAbsent(pos.asLong(), key -> new ConcurrentHashMap<>());
    }

    public static SubstationWearData load(CompoundTag tag, HolderLookup.Provider registries) {
        SubstationWearData data = new SubstationWearData();
        for (Tag entry : tag.getList("sites", Tag.TAG_COMPOUND)) {
            CompoundTag site = (CompoundTag) entry;
            Map<String, BatteryWear> types = data.site(BlockPos.of(site.getLong("pos")));
            CompoundTag wear = site.getCompound("wear");
            for (String type : wear.getAllKeys()) {
                CompoundTag value = wear.getCompound(type);
                types.put(type, new BatteryWear(value.getDouble("wear"), value.getInt("refurbs")));
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        sites.forEach((pos, types) -> {
            if (types.isEmpty()) return;
            CompoundTag wear = new CompoundTag();
            types.forEach((type, value) -> {
                CompoundTag one = new CompoundTag();
                one.putDouble("wear", value.wear());
                one.putInt("refurbs", value.refurbs());
                wear.put(type, one);
            });
            CompoundTag site = new CompoundTag();
            site.putLong("pos", pos);
            site.put("wear", wear);
            list.add(site);
        });
        tag.put("sites", list);
        return tag;
    }
}
