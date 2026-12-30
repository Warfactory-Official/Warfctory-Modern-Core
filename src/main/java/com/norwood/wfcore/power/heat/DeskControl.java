package com.norwood.wfcore.power.heat;

import net.minecraft.sounds.SoundEvent;

import com.norwood.wfcore.common.sound.WFSounds;

import java.util.function.Supplier;

/** What switches a boiler or heating bed on and off. */
public enum DeskControl {

    WHEEL(6, WFSounds.DESK_WHEEL),
    LEVER(4, WFSounds.DESK_LEVER),
    BUTTON(2, WFSounds.DESK_BUTTON);

    /** Pictures side by side on the sheet, shut to open. */
    public final int frames;
    final Supplier<SoundEvent> sound;

    DeskControl(int frames, Supplier<SoundEvent> sound) {
        this.frames = frames;
        this.sound = sound;
    }
}
