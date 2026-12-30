package com.norwood.wfcore.power.heat.client;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Ironwork of one furnace stack, the hearth door on side {@code front} and round the chimney a flared brick shell. */
final class BlastMesh extends ShellMesh {

    private static final float DOOR = 0.36F, SILL = 1.1F, LINTEL = 1.86F;
    /** Of the chimney: growth of its radius per block, the rim over its top block, the wall at the mouth as a share of the rim. */
    private static final float FLARE = 0.04F, LIP = 0.4F, MOUTH = 0.76F;

    BlastMesh(int height, int shoulder, int front, Sprites sprites) {
        super(3, height, 0xFF1A1210, sprites);
        cold = true;
        band(1);
        band(shoulder - 2 * PIXEL);
        chimney(shoulder);
        for (int end = -1; end <= 1; end += 2) box(front, end * (DOOR + PIXEL), 1.5F * PIXEL, SILL, LINTEL, 0, 2 * PIXEL, TRIM, 0);
        box(front, 0, DOOR + 2.5F * PIXEL, LINTEL, LINTEL + 2 * PIXEL, 0, 3 * PIXEL, 0, TRIM);
        box(front, 0, DOOR + 2.5F * PIXEL, SILL - 2 * PIXEL, SILL, 0, 4 * PIXEL, 0, TRIM);
        for (int bar = -1; bar <= 1; bar++) box(front, bar * 0.2F, 0.5F * PIXEL, SILL, LINTEL, PIXEL, 1.6F * PIXEL, TRIM, 0);
        cold = false;
        Vec3 normal = normal(front), right = right(normal), wall = normal.scale(width + OVER_CASING), left = wall.subtract(right.scale(DOOR)), end = wall.add(right.scale(DOOR));
        plate(left.add(0, LINTEL, 0), left.add(0, SILL, 0), end.add(0, SILL, 0), end.add(0, LINTEL, 0), null);
    }

    /** Share of the fire's glow at {@code rise}: whole down in the shaft, none at the rim. */
    float reach(float rise) {
        float left = Mth.clamp(1 - (rise - 1) * height / LIP, 0, 1);
        return left * left;
    }

    private void band(float y) {
        float thick = 1.5F * PIXEL;
        for (int side = 0; side < 8; side += 2) {
            for (int along = -1; along <= 1; along++) box(side, along, 0.5F, y - 2 * PIXEL, y + 2 * PIXEL, 0, thick, 0, TRIM);
            if (side % 4 == 0) for (int end = -1; end <= 1; end += 2) box(side, end * (width + thick / 2), thick / 2, y - 2 * PIXEL, y + 2 * PIXEL, -thick, thick, 0, TRIM);
        }
    }

    private void chimney(int foot) {
        float top = height + LIP, rim = 1 + FLARE * (top - foot);
        for (float low = foot; low < top; low++) {
            float high = Math.min(top, low + 1);
            Vec3[] under = shell(foot, low), over = shell(foot, high);
            for (int side = 0; side < 8; side++) {
                int next = (side + 1) % 8;
                quad(sprites.plate(), 16, over[side], under[side], under[next], over[next], 0, 16 * (1 - high + low), 16, 16, WHITE, null);
            }
        }
        for (int up = foot + 1; up < height; up++) hoop(1 + FLARE * (up - foot), up, 1.5F * PIXEL, 2 * PIXEL);
        hoop(rim, top, 2 * PIXEL, 2 * PIXEL);
        Vec3[] lip = ring(rim * MOUTH, 0, top + 2 * PIXEL), shaft = ring(0.5F, 0.5F * SQRT_OF_TWO, height + OVER_CASING, false);
        around(lip, ring(rim, 2 * PIXEL, top + 2 * PIXEL), TRIM + 4);
        cold = false;
        for (int side = 0; side < 8; side++) inner(lip, shaft, side);
        cold = true;
    }

    private Vec3[] shell(int foot, float y) {
        return ring(1 + FLARE * (y - foot), OVER_CASING, y);
    }

    @Override
    float[] stays(int side) {
        return new float[0];
    }
}
