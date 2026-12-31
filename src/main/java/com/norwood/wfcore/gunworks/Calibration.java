package com.norwood.wfcore.gunworks;

import java.util.Comparator;
import java.util.List;

import net.minecraft.nbt.CompoundTag;

/** Parts made per setup; one more setup than the machine holds drops the one unused longest. */
public final class Calibration {

    /** Parts to full calibration. */
    public static final int FULL = 32;
    private static final String MADE = "made", USED = "used", CLOCK = "";

    private Calibration() {}

    /** 0 .. 1; the first parts teach the most. */
    public static float level(CompoundTag setups, String setup) {
        float left = 1 - Math.min(1, setups.getCompound(setup).getInt(MADE) / (float) FULL);
        return 1 - left * left;
    }

    /** Most recently used first. */
    public static List<String> known(CompoundTag setups) {
        return setups.getAllKeys().stream().filter(key -> !key.equals(CLOCK))
                .sorted(Comparator.comparingInt((String key) -> setups.getCompound(key).getInt(USED)).reversed()).toList();
    }

    public static void learn(CompoundTag setups, String setup, int held) {
        int now = setups.getInt(CLOCK) + 1;
        setups.putInt(CLOCK, now);
        CompoundTag entry = setups.getCompound(setup);
        entry.putInt(MADE, Math.min(FULL, entry.getInt(MADE) + 1));
        entry.putInt(USED, now);
        setups.put(setup, entry);
        known(setups).stream().skip(held).forEach(setups::remove);
    }
}
