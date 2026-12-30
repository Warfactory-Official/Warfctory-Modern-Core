package com.norwood.wfcore.power.steam_main;

import com.gregtechceu.gtceu.api.pipenet.LevelPipeNet;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import com.norwood.wfcore.common.world.LevelSavedCache;

public class LevelSteamNet extends LevelPipeNet<SteamMainProperties, SteamNet> {

    private static final String DATA_ID = "wfcore_steam_main_net";

    private static final LevelSavedCache<LevelSteamNet> CACHE = LevelSavedCache.perLevel(DATA_ID,
            level -> new SavedData.Factory<>(() -> new LevelSteamNet(level),
                    (tag, provider) -> new LevelSteamNet(level, tag, provider)));

    public static LevelSteamNet getOrCreate(ServerLevel level) {
        return CACHE.get(level);
    }

    public LevelSteamNet(ServerLevel level) {
        super(level);
    }

    public LevelSteamNet(ServerLevel level, CompoundTag tag, HolderLookup.Provider provider) {
        super(level, tag, provider);
    }

    @Override
    protected SteamNet createNetInstance() {
        return new SteamNet(this);
    }

    void tickNets(ServerLevel level) {
        for (Object net : pipeNets.toArray()) {
            if (net != null) ((SteamNet) net).tick(level);
        }
    }
}
