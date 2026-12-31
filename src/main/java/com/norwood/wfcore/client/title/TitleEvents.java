package com.norwood.wfcore.client.title;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.sound.WFSounds;

@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class TitleEvents {
    private static Music menuMusic;
    private static float musicGain = 1;
    private static boolean receivingAgain;

    private TitleEvents() {
    }

    @SubscribeEvent
    static void onScreen(ScreenEvent.Opening event) {
        if (event.getNewScreen().getClass() == TitleScreen.class) {
            event.setNewScreen(new WFTitleScreen());
        }
    }

    /** Menu track on every screen while no level is loaded (world and server lists included). */
    @SubscribeEvent
    static void onMusic(SelectMusicEvent event) {
        if (Minecraft.getInstance().level == null) {
            if (TitleIntro.quiet()) {
                event.overrideMusic(null);
                return;
            }
            if (menuMusic == null) {
                menuMusic = new Music(WFSounds.TITLE_MUSIC, 0, 0, false);
            }
            event.overrideMusic(menuMusic);
        }
    }

    @SubscribeEvent
    static void onFrame(RenderFrameEvent.Post event) {
        float gain = TitleIntro.musicGain();
        if (gain != musicGain) {
            musicGain = gain;
            Minecraft.getInstance().getSoundManager().updateSourceVolume(SoundSource.MUSIC, 1);
        }
    }

    @SubscribeEvent
    static void onJoin(ClientPlayerNetworkEvent.LoggingIn event) {
        TitleIntro.stop();
        Minecraft.getInstance().getMusicManager().stopPlaying();
    }

    /** Login opens two of these screens in a row. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onReceiving(ScreenEvent.Opening event) {
        receivingAgain = event.getCurrentScreen() instanceof ReceivingLevelScreen && event.getNewScreen() instanceof ReceivingLevelScreen;
    }

    @SubscribeEvent
    static void onClosing(ScreenEvent.Closing event) {
        if (event.getScreen() instanceof ReceivingLevelScreen && !receivingAgain) {
            TitleVideo.close();
        }
        receivingAgain = false;
    }
}
