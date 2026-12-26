package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.function.BooleanSupplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

final class MachineLoop extends AbstractTickableSoundInstance {

    private static final float FADE = 0.1F;

    private final BooleanSupplier on;

    private MachineLoop(SoundEvent sound, Vec3 at, BooleanSupplier on) {
        super(sound, SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.on = on;
        this.looping = true;
        this.volume = FADE;
        this.x = at.x;
        this.y = at.y;
        this.z = at.z;
    }

    static void play(SoundEvent sound, Vec3 at, BooleanSupplier on) {
        Minecraft.getInstance().getSoundManager().play(new MachineLoop(sound, at, on));
    }

    @Override
    public void tick() {
        volume = Math.min(1, volume + (on.getAsBoolean() ? FADE : -FADE));
        if (volume <= 0) {
            stop();
        }
    }
}
