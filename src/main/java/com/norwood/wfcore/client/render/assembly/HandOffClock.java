package com.norwood.wfcore.client.render.assembly;

import net.minecraft.util.Mth;

/** Smooth time of a hand-off from the factory's, which is synced in steps; it may turn round on the way. Ticks; no Minecraft state. */
final class HandOffClock {

    /** Share of its lateness caught up a tick, and the most it moves in one. */
    private static final float CATCH_UP = 0.1F, FASTEST = 2;

    /** No game time. */
    static final long NEVER = -1;

    private final int step, end;
    private Object heard;
    /** The factory's time by now; runs on between two messages. */
    private int reached, synced;
    private float shown, before;
    private boolean running, back;

    /** @param step most ticks between two messages */
    HandOffClock(int step, int end) {
        this.step = step;
        this.end = end;
    }

    /**
     * @param message another object with every message
     * @param now     the factory's time in it, -1 = no hand-off
     * @param back    it runs backwards
     */
    void tick(Object message, int now, boolean back) {
        before = shown;
        boolean news = message != heard;
        heard = message;
        if (now < 0) {
            // Over there; what is left of it is still shown.
            if (running) {
                shown = Mth.clamp(shown + (this.back ? -1 : 1), 0, end);
                running = shown > 0 && shown < end;
            }
            return;
        }
        boolean next = news && !back && now < shown - 2 * step;
        if (!running || next) {
            running = true;
            shown = before = reached = now;
        } else {
            int way = back ? -1 : 1;
            reached = news && now != synced || back != this.back ? now : Mth.clamp(reached + way, Math.max(0, now - step), Math.min(end, now + step));
            shown = Mth.clamp(shown + Mth.clamp(way + CATCH_UP * (reached - shown - way), -FASTEST, FASTEST), 0, end);
        }
        synced = now;
        this.back = back;
    }

    /** Ticks to make up for since game time {@code last}, {@code most} at most; -1 = too long ago, or time went back: start anew. */
    static int due(long last, long now, int most) {
        return last == NEVER || now < last || now - last > most ? -1 : (int) (now - last);
    }

    boolean running() {
        return running;
    }

    float at(float partial) {
        return Mth.lerp(partial, before, shown);
    }
}
