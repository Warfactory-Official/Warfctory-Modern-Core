package com.norwood.wfcore.power.heat;

import net.minecraft.util.Mth;

/** Client side: readings a desk shows, each a share of its scale, eased from tick to tick. */
public final class Needles {

    private float[] now, last;

    public void move(float... goal) {
        if (now == null) now = goal;
        last = now.clone();
        for (int i = 0; i < goal.length; i++) now[i] = Mth.lerp(0.2F, now[i], goal[i]);
    }

    public float at(int index, float partialTick) {
        return now == null ? 0 : Mth.lerp(partialTick, last[index], now[index]);
    }
}
