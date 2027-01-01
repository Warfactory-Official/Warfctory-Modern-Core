package com.norwood.wfcore.client.render.assembly;

import net.minecraft.util.Mth;

/** Smooth build progress from a machine's, which is synced in steps. Ticks; no Minecraft state. */
final class BuildClock {

    /** Ticks a finished build is kept. */
    static final int HOLD = 30;
    /** Share of a build caught up a tick when shown late. */
    private static final float CATCH_UP = 0.01F;

    private final int step;
    private int duration = 1;
    private int synced;
    /** {@link #synced} run on at the machine's rate. */
    private int reached;
    private float shown;
    private float before;
    private int hold;
    private boolean started;

    /** @param step most ticks between two syncs */
    BuildClock(int step) {
        this.step = step;
    }

    /**
     * @param now      synced progress
     * @param duration of the recipe, 0 = none
     * @param running  false = stalled
     * @return false once there is nothing to show
     */
    boolean tick(int now, int duration, boolean running) {
        before = shown;
        if (hold > 0) {
            if (--hold > 0) {
                return true;
            }
            started = false;
        }
        if (started && reached >= this.duration - step && (duration == 0 || now < synced)) {
            shown = this.duration;
            hold = HOLD;
            return true;
        }
        if (duration == 0) {
            started = false;
            return false;
        }
        int progress = now != synced || !running || !started ? now : Math.min(reached + 1, now + step);
        if (!started || now < synced) {
            shown = before = progress;
        }
        started = true;
        this.duration = duration;
        synced = now;
        reached = progress;
        float late = progress - shown;
        shown = Mth.clamp(late > 4 ? shown + Math.min(late, Math.max(1.5F, duration * CATCH_UP))
                : shown + (running ? Math.max(0, 1 + 0.1F * (late - 1)) : Math.max(0, 0.3F * late)), 0, duration);
        return true;
    }

    /** 0..1 */
    float at(float partial) {
        return Mth.lerp(partial, before, shown) / duration;
    }
}
