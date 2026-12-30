package com.norwood.wfcore.power.steam_main;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import com.norwood.wfcore.WFCore;

@EventBusSubscriber(modid = WFCore.MOD_ID)
final class SteamMainEvents {

    private SteamMainEvents() {}

    @SubscribeEvent
    static void tick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) LevelSteamNet.getOrCreate(level).tickNets(level);
    }
}
