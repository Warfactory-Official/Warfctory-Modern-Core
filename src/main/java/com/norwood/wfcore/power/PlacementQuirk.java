package com.norwood.wfcore.power;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import com.norwood.wfcore.common.world.LevelSavedCache;

import it.unimi.dsi.fastutil.HashCommon;

import java.security.SecureRandom;

/**
 * Individual traits of a machine by where it stands: replacing it does not reroll them. Keyed by a random secret of the
 * save, so traits seen in play tell nothing about the world seed.
 */
public final class PlacementQuirk extends SavedData {

    private static final LevelSavedCache<PlacementQuirk> CACHE = LevelSavedCache.overworld("wfcore_placement_quirk",
            new SavedData.Factory<>(PlacementQuirk::new, PlacementQuirk::new));

    private final long secret;

    private PlacementQuirk() {
        secret = new SecureRandom().nextLong();
        setDirty();
    }

    private PlacementQuirk(CompoundTag tag, HolderLookup.Provider registries) {
        secret = tag.getLong("secret");
    }

    public static void prime(ServerLevel level) {
        CACHE.get(level);
    }

    /** Evenly spread bits, the same for {@code pos} as long as the save lives. */
    public static long at(ServerLevel level, BlockPos pos) {
        return at(CACHE.get(level).secret ^ level.getSeed(), pos);
    }

    static long at(long key, BlockPos pos) {
        return HashCommon.murmurHash3(HashCommon.murmurHash3(key) ^ HashCommon.murmurHash3(pos.asLong()));
    }

    /** {@link #at} as an even spread from -1 to 1. */
    public static double share(ServerLevel level, BlockPos pos) {
        return (at(level, pos) >>> 11) * 0x1p-52 - 1;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong("secret", secret);
        return tag;
    }
}
