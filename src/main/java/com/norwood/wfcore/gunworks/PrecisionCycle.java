package com.norwood.wfcore.gunworks;

import net.minecraft.util.Mth;

/** One job, 0 .. 1: door shut, piece after piece, tool change half way, door open. */
public final class PrecisionCycle {

    /** As in tools/gunworks_models.py. */
    public static final int PIECES = 8;
    /** Over each piece. */
    public static final Toolpath PATH = new Toolpath(1, 6);
    private static final float SHUT = 0.05F, FIRST = 0.08F, LAST = 0.92F;
    public static final float OPENS = 0.95F;
    private static final float ARRIVED = 0.2F, LEAVES = 0.92F, TILT = 0.45F;

    private PrecisionCycle() {}

    private static float ease(float share) {
        return (float) Mth.smoothstep(Mth.clamp(share, 0, 1));
    }

    private static float along(float job) {
        return Mth.clamp((job - FIRST) / (LAST - FIRST), 0, 1) * PIECES;
    }

    public static int piece(float job) {
        return Math.min(PIECES - 1, (int) along(job));
    }

    private static float share(float job) {
        return along(job) - piece(job);
    }

    public static boolean isCutting(float job) {
        return job > FIRST && job < LAST && share(job) > ARRIVED && share(job) < LEAVES;
    }

    /** 0 = shut, 1 = open. */
    public static float door(float job) {
        return job < 0.5F ? 1 - ease(job / SHUT) : ease((job - OPENS) / (1 - OPENS));
    }

    /** Of a piece's blank, 0 .. 1. */
    public static float cut(int piece, float job) {
        int now = piece(job);
        return piece < now ? 1 : piece > now ? 0 : Mth.clamp((share(job) - ARRIVED) / (LEAVES - ARRIVED), 0, 1);
    }

    /** From the piece before, 0 .. 1. */
    public static float arrival(float job) {
        return ease(share(job) / ARRIVED);
    }

    /** 0 = on the piece, 1 = clear of it. */
    public static float lift(float job) {
        return job <= FIRST || job >= LAST ? 1 : Math.max(1 - ease((share(job) - ARRIVED * 0.6F) / (ARRIVED * 0.4F)), ease((share(job) - LEAVES) / (1 - LEAVES)));
    }

    /** Of the cradle, rad: one row up, then the other. */
    public static float tilt(float job) {
        float turn = ease((along(job) - PIECES / 2F) / ARRIVED);
        return door(job) > 0 ? TILT * (1 - 2 * turn) * (1 - door(job)) : TILT * (1 - 2 * turn);
    }

    /** Tool wheel, turns. */
    public static float tools(float job) {
        return (piece(job) + arrival(job)) / 12;
    }
}
