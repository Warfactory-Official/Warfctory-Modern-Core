package com.norwood.wfcore.gunworks;

import net.minecraft.util.Mth;

/** One job, 0 .. 1: clamp, plunge, cut layer by layer, lift, release. */
public final class MillCycle {

    public static final Toolpath PATH = new Toolpath(3, 3);
    private static final float CLAMPED = 0.06F, DOWN = 0.1F, CUT = 0.9F, UP = 0.94F;

    private MillCycle() {}

    public static boolean isCutting(float at) {
        return at >= DOWN && at < CUT;
    }

    /** 0 = open, 1 = holds the work. */
    public static float grip(float at) {
        return at < UP ? Math.min(1, at / CLAMPED) : 1 - (at - UP) / (1 - UP);
    }

    /** 0 = lifted, 1 = in the work. */
    public static float plunge(float at) {
        return at < CUT ? Mth.clamp((at - CLAMPED) / (DOWN - CLAMPED), 0, 1) : Math.max(0, 1 - (at - CUT) / (UP - CUT));
    }

    /** Of the {@link #PATH}. */
    public static float cut(float at) {
        return Mth.clamp((at - DOWN) / (CUT - DOWN), 0, 1);
    }

    /** Cutter on the work, -1 .. 1; idle = in the middle. */
    public static float along(float at) {
        return PATH.along(cut(at)) * plunge(at);
    }

    public static float across(float at) {
        return PATH.across(cut(at)) * plunge(at);
    }
}
