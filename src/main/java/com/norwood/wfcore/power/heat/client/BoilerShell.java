package com.norwood.wfcore.power.heat.client;

import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.power.heat.BoilerKind;

import java.util.ArrayList;
import java.util.List;

/** Pressure shell of a boiler: a drum of smooth plates with a round top, and its ribs. */
final class BoilerShell extends ShellMesh {

    /** Share of the radius and of the cap's height, from the pole to the belt. */
    private static final float[][] CAP = { { 0.25F, 0.97F }, { 0.5F, 0.866F }, { 0.866F, 0.5F }, { 1, 0 } };

    final List<Face> burst = new ArrayList<>();
    private final int cap;

    BoilerShell(BoilerKind kind, Sprites sprites) {
        super(kind.width, kind.height, kind.colour, sprites);
        cap = kind.cap;

        out = burst;
        belt(0, height - cap);
        cold = true;
        whole.addAll(burst);
        inside();
        cold = false;
        out = whole;
        cap();
        neck();
    }

    @Override
    float[] stays(int side) {
        return side % 2 == 1 ? new float[] { 0 } : width > 2 ? new float[] { -0.5F, 0.5F } : new float[0];
    }

    private float capHeight(float share) {
        return height - cap + cap * share;
    }

    private void cap() {
        for (int i = 1; i < CAP.length; i++) {
            float[] pole = CAP[i - 1], belt = CAP[i];
            Vec3[] high = ring(pole[0], 0, capHeight(pole[1])), low = ring(belt[0], 0, capHeight(belt[1]));
            for (int side = 0; side < 8; side++) {
                int next = (side + 1) % 8;
                plate(high[side], low[side], low[next], high[next], null);
                for (float along : stays(side)) bar(side, along, pole[0], high[side].y, belt[0], low[side].y);
            }
            if (belt[0] < 1) hoop(belt[0], capHeight(belt[1]), 1.5F * PIXEL, 1.5F * PIXEL);
        }
        around(ring(0, 0, capHeight(CAP[0][1])), ring(CAP[0][0], 0, capHeight(CAP[0][1])), TRIM + 4);
    }

    /** What the open top of a burst boiler shows. */
    private void inside() {
        Vec3[] low = ring(1, 0, OVER_CASING), high = ring(1, 0, height - cap), middle = ring(0, 0, OVER_CASING);
        for (int side = 0; side < 8; side++) inner(low, middle, side);
        for (int side = 1; side < 8; side += 2) inner(high, low, side);
    }

    /** Rib from the pole towards the belt, between two parallels. */
    private void bar(int side, float along, float upperShare, double high, float lowerShare, double low) {
        Vec3 normal = normal(side), right = right(normal);
        double wall = wall(side);
        Vec3 up = normal.scale(wall * upperShare).add(right.scale(along * upperShare)).add(0, high, 0);
        Vec3 down = normal.scale(wall * lowerShare).add(right.scale(along * lowerShare)).add(0, low, 0);
        Vec3 half = right.scale(1.5 * PIXEL), off = up.subtract(down).cross(right).normalize().scale(-PIXEL);
        if (off.dot(normal) < 0) off = off.scale(-1);
        Vec3 a = up.subtract(half), b = down.subtract(half), c = down.add(half), d = up.add(half);
        quad(sprites.trim(), 32, a.add(off), b.add(off), c.add(off), d.add(off), TRIM, 0, TRIM + 3, 16, WHITE, null);
        quad(sprites.trim(), 32, a, b, b.add(off), a.add(off), TRIM, 0, TRIM + 1, 16, WHITE, null);
        quad(sprites.trim(), 32, d.add(off), c.add(off), c, d, TRIM, 0, TRIM + 1, 16, WHITE, null);
    }

    private void neck() {
        float top = height + 4 * PIXEL, foot = height - cap * (1 - CAP[0][1]);
        Vec3[] high = ring(NECK, 0, top, true), low = ring(NECK, 0, foot, true);
        for (int side = 0; side < 8; side += 2) {
            quad(sprites.pipe(), 16, high[side], low[side], low[side + 1], high[side + 1], 3, 3, 13, 8, WHITE, null);
        }
        quad(sprites.pipe(), 16, new Vec3(-NECK, top, -NECK), new Vec3(-NECK, top, NECK), new Vec3(NECK, top, NECK), new Vec3(NECK, top, -NECK), 3, 3, 13, 13,
                WHITE, null);
    }

}
