package com.norwood.wfcore.gunworks;

import net.minecraft.util.Mth;

/** Cutter over a blank: lane beside lane, layer below layer, without lifting. Shares 0 .. 1, places -1 .. 1. */
public record Toolpath(int layers, int lanes) {

    /** Share of a pass spent stepping over to its lane. */
    private static final float STEP = 0.15F;

    public int passes() {
        return layers * lanes;
    }

    public int pass(float share) {
        return Math.min(passes() - 1, (int) (share * passes()));
    }

    /** Of the {@link #pass}. */
    public float within(float share) {
        return share * passes() - pass(share);
    }

    private float lane(int pass) {
        int in = pass % lanes;
        return (2 * (pass / lanes % 2 == 0 ? in : lanes - 1 - in) + 1F) / lanes - 1;
    }

    public float along(float share) {
        float at = within(share) * 2 - 1;
        return pass(share) % 2 == 0 ? at : -at;
    }

    public float across(float share) {
        int pass = pass(share);
        return Mth.lerp(stepped(share), lane(Math.max(0, pass - 1)), lane(pass));
    }

    /** Layers taken where the cutter is. */
    public float depth(float share) {
        int pass = pass(share);
        return Mth.lerp(stepped(share), Math.max(0, pass - 1) / lanes, pass / lanes) + 1;
    }

    private float stepped(float share) {
        return (float) Mth.smoothstep(Math.min(1, within(share) / STEP));
    }

    /** Layers taken at a place, {@code within} of the {@code pass} done. */
    public int taken(float along, float across, int pass, float within) {
        int lane = Mth.clamp((int) ((across + 1) / 2 * lanes), 0, lanes - 1), taken = pass / lanes;
        int turn = taken % 2 == 0 ? lane : lanes - 1 - lane, now = pass % lanes;
        boolean passed = pass % 2 == 0 ? along <= within * 2 - 1 : along >= 1 - within * 2;
        return turn < now || turn == now && passed ? taken + 1 : taken;
    }
}
