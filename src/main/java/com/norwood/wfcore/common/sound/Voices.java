package com.norwood.wfcore.common.sound;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** One-shots of one machine; a sound never overlaps itself. */
public final class Voices {

    private final Map<SoundEvent, Long> until = new HashMap<>();

    /**
     * @param ticks  length of the recording
     * @param volume above 1 carries further, not louder
     */
    public void play(ServerLevel level, BlockPos at, SoundEvent sound, int ticks, float volume) {
        long now = level.getGameTime();
        if (now < until.getOrDefault(sound, 0L)) return;
        until.put(sound, now + ticks);
        level.playSound(null, at, sound, SoundSource.BLOCKS, volume, 1);
    }
}
