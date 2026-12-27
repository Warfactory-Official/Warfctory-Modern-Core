package com.norwood.wfcore.radar.data;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.saveddata.SavedData;

import com.norwood.wfcore.common.world.LevelSavedCache;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;

public class CalibratorData extends SavedData {

    private static final String DATA_NAME = "wfcore_calibrators";

    /** Position -> game time a player placed it. */
    private final Long2LongOpenHashMap placed = new Long2LongOpenHashMap();

    public CalibratorData() {}

    public CalibratorData(CompoundTag tag, HolderLookup.Provider registries) {
        long[] positions = tag.getLongArray("positions"), times = tag.getLongArray("times");
        for (int i = 0; i < times.length; i++) {
            placed.put(positions[i], times[i]);
        }
    }

    private static final LevelSavedCache<CalibratorData> CACHE = LevelSavedCache.perLevel(DATA_NAME,
            new SavedData.Factory<>(CalibratorData::new, CalibratorData::new));

    public static CalibratorData get(ServerLevel level) {
        return CACHE.get(level);
    }

    public synchronized void add(BlockPos pos, long time) {
        if (placed.put(pos.asLong(), time) != time) {
            setDirty();
        }
    }

    public synchronized void remove(BlockPos pos) {
        if (placed.remove(pos.asLong()) != placed.defaultReturnValue()) {
            setDirty();
        }
    }

    public synchronized boolean hasWithin(int tx, int tz, int tol, long since) {
        long tolSq = (long) tol * tol;
        for (Long2LongMap.Entry entry : placed.long2LongEntrySet()) {
            if (entry.getLongValue() < since) {
                continue;
            }
            BlockPos p = BlockPos.of(entry.getLongKey());
            long dx = p.getX() - tx;
            long dz = p.getZ() - tz;
            if (dx * dx + dz * dz <= tolSq) {
                return true;
            }
        }
        return false;
    }

    @Override
    public synchronized CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLongArray("positions", placed.keySet().toLongArray());
        tag.putLongArray("times", placed.values().toLongArray());
        return tag;
    }
}
