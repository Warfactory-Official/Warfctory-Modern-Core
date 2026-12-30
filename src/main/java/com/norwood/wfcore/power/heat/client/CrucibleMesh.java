package com.norwood.wfcore.power.heat.client;

import net.minecraft.world.phys.Vec3;

/** The alloyer's pot: a brick octagon in iron hoops, open at the top. */
final class CrucibleMesh extends ShellMesh {

    /** Share of the radius: the rim outside, the wall inside. */
    static final float RIM = 1.07F, WALL = 0.8F;
    static final float FLOOR = 1.05F, TOP = 2.75F;

    CrucibleMesh(Sprites sprites) {
        super(3, 3, 0xFFFFFF, sprites);
        belt(0, 2);
        Vec3[] foot = ring(1, 0, 2), rim = ring(RIM, 0, TOP), low = ring(WALL, 0, FLOOR), middle = ring(0, 0, FLOOR);
        for (int side = 0; side < 8; side++) plate(rim[side], foot[side], foot[(side + 1) % 8], rim[(side + 1) % 8], null);
        hoop(RIM, TOP, 2 * PIXEL, PIXEL);
        cold = true;
        around(ring(WALL, 0, TOP + 2 * PIXEL), ring(RIM, PIXEL, TOP + 2 * PIXEL), TRIM + 4);
        for (int side = 0; side < 8; side++) {
            inner(ring(WALL, 0, TOP + 2 * PIXEL), low, side);
            inner(low, middle, side);
        }
    }

    @Override
    float[] stays(int side) {
        return side % 2 == 1 ? new float[] { 0 } : new float[0];
    }
}
