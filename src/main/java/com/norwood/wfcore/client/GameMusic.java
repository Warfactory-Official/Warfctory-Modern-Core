package com.norwood.wfcore.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.SelectMusicEvent;

import com.norwood.wfcore.WFCore;

/** Featured artists in place of vanilla's ambient music. Tracks: {@code sounds.json}; credits: {@code music_credits.json}. */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
final class GameMusic {
    /** Unregistered: a registry entry would have to match the server's. */
    private static final Holder<SoundEvent> TRACKS = Holder.direct(SoundEvent.createVariableRangeEvent(WFCore.id("game_music")));

    private GameMusic() {
    }

    @SubscribeEvent
    static void onMusic(SelectMusicEvent event) {
        Music music = event.getMusic();
        if (Minecraft.getInstance().level != null && music != null && !music.replaceCurrentMusic()
                && music.getEvent().value().getLocation().getNamespace().equals("minecraft")) {
            event.setMusic(new Music(TRACKS, music.getMinDelay(), music.getMaxDelay(), false));
        }
    }
}
