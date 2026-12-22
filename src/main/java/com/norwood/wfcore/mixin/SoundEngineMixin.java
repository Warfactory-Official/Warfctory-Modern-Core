package com.norwood.wfcore.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.norwood.wfcore.client.title.TitleIntro;
import com.norwood.wfcore.common.sound.WFSounds;

@Mixin(SoundEngine.class)
public class SoundEngineMixin {
    @ModifyExpressionValue(method = {"play", "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/sounds/SoundInstance;getVolume()F"))
    private float wfcore$fadeMenuMusic(float volume, SoundInstance sound) {
        return WFSounds.TITLE_MUSIC.getId().equals(sound.getLocation()) ? volume * TitleIntro.musicGain() : volume;
    }
}
