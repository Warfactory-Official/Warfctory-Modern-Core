package com.norwood.wfcore.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.norwood.wfcore.client.title.TitleIntro;
import com.norwood.wfcore.common.sound.WFSounds;

@Mixin(SoundEngine.class)
public class SoundEngineMixin {
    @ModifyExpressionValue(method = {"play", "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/sounds/SoundInstance;getVolume()F"))
    private float wfcore$fadeMenuMusic(float volume, SoundInstance sound) {
        return WFSounds.TITLE_MUSIC.getId().equals(sound.getLocation()) ? volume * TitleIntro.musicGain() : volume;
    }

    /** Vanilla stops for good whatever is at 0 when a slider moves, whichever slider. */
    @ModifyExpressionValue(method = "lambda$updateCategoryVolume$1", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/SoundEngine;calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F"))
    private float wfcore$keepSilentLoops(float volume, @Local(argsOnly = true) SoundInstance sound) {
        return wfcore$isLiveLoop(sound) ? Math.max(volume, Float.MIN_NORMAL) : volume;
    }

    /** Vanilla drops the channel of a muted loop and still reports it active. */
    @ModifyExpressionValue(method = "tickNonPaused", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;getSoundSourceVolume(Lnet/minecraft/sounds/SoundSource;)F"))
    private float wfcore$keepMutedLoops(float volume, @Local SoundInstance sound) {
        return wfcore$isLiveLoop(sound) ? 1 : volume;
    }

    @ModifyExpressionValue(method = "play", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/sounds/SoundInstance;canStartSilent()Z"))
    private boolean wfcore$startMutedLoops(boolean silent, SoundInstance sound) {
        return silent || wfcore$isLiveLoop(sound);
    }

    @Unique
    private static boolean wfcore$isLiveLoop(SoundInstance sound) {
        return sound.isLooping() && sound instanceof TickableSoundInstance loop && !loop.isStopped();
    }
}
