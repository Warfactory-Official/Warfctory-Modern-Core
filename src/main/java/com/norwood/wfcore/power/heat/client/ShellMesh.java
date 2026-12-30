package com.norwood.wfcore.power.heat.client;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Low poly octagonal vessel of plates and trim. Origin at the ground centre.
 * Sides run left to right as seen from outside: 0 north, 1 the slant after it, 2 west, and so on.
 */
abstract class ShellMesh {

    /**
     * @param glow  the same face in plain white, for the heat; null where it stays cold
     * @param rise  height of the corners as a share of the vessel's
     * @param zone  {@code 4 * layer + corner}, the light it takes; the last zone lies above the vessel
     * @param cover casing block the face hides, from the ground centre; drawn only over a casing. Null for none
     */
    record Face(BakedQuad quad, @Nullable BakedQuad glow, float red, float green, float blue, float[] rise, int zone, @Nullable BlockPos cover) {}

    record Sprites(TextureAtlasSprite trim, TextureAtlasSprite plate, TextureAtlasSprite pipe, TextureAtlasSprite white) {}

    static final float PIXEL = 1 / 16F, SQRT_OF_TWO = Mth.SQRT_OF_TWO, OVER_CASING = 0.01F, NECK = 5 * PIXEL;
    static final int WHITE = 0xFFFFFF, INSIDE = 0x555555;
    /** First row of the sheet's horizontal trim and first column of its upright one. */
    static final int TRIM = 16;
    final Sprites sprites;
    final int height;
    final List<Face> whole = new ArrayList<>();
    final float width, slant;
    /** Of the plates. */
    private final int colour;
    /** Where new faces go. */
    List<Face> out = whole;
    /** New faces never glow. */
    boolean cold;

    ShellMesh(int width, int height, int colour, Sprites sprites) {
        this.sprites = sprites;
        this.height = height;
        this.colour = colour;
        this.width = width / 2F;
        slant = (width - 1) / SQRT_OF_TWO;
    }

    /** Where ribs stand on a side, from its middle. */
    abstract float[] stays(int side);

    final Vec3[] ring(float share, float out, float y) {
        return ring(width * share + out, slant * share + out, y, false);
    }

    static Vec3[] ring(float flat, float slant, float y, boolean square) {
        float t = square ? flat : slant * SQRT_OF_TWO - flat;
        return new Vec3[] { new Vec3(t, y, -flat), new Vec3(-t, y, -flat), new Vec3(-flat, y, -t), new Vec3(-flat, y, t), new Vec3(-t, y, flat),
                new Vec3(t, y, flat), new Vec3(flat, y, t), new Vec3(flat, y, -t) };
    }

    final void belt(int from, int to) {
        for (int up = from; up < to; up++) {
            float flat = width + OVER_CASING, slanted = (flat + width - 1) / SQRT_OF_TWO;
            Vec3[] low = ring(flat, slanted, up, false), high = ring(flat, slanted, up + 1, false);
            for (int side = 0; side < 8; side++) {
                Vec3 normal = normal(side), right = right(normal);
                if (side % 2 == 1) {
                    plate(high[side], low[side], low[(side + 1) % 8], high[(side + 1) % 8], null);
                } else {
                    for (int along = 1 - (int) width; along < width - 1; along++) {
                        Vec3 left = normal.scale(flat).add(right.scale(along - 0.5)), end = left.add(right);
                        Vec3 cell = normal.scale((int) width).add(right.scale(along));
                        plate(left.add(0, up + 1, 0), left.add(0, up, 0), end.add(0, up, 0), end.add(0, up + 1, 0),
                                new BlockPos((int) Math.round(cell.x), up, (int) Math.round(cell.z)));
                    }
                }
                for (float along : stays(side)) box(side, along, 1.5F * PIXEL, up, up + 1, 0, PIXEL, TRIM, 0);
            }
        }
        for (int up = from; up <= to; up++) hoop(1, up, 2 * PIXEL, 2 * PIXEL);
    }

    final void hoop(float share, float y, float half, float thick) {
        around(ring(share, thick, y + half), ring(share, thick, y - half), TRIM + 4);
        around(ring(share, -3 * PIXEL, y + half), ring(share, thick, y + half), TRIM + 3);
        around(ring(share, thick, y - half), ring(share, -3 * PIXEL, y - half), TRIM + 3);
        if (share < 1) return;
        for (int side = 0; side < 8; side++) {
            for (float along : stays(side)) box(side, along, 1.5F * PIXEL, y - 1.5F * PIXEL, y + 1.5F * PIXEL, thick, thick + PIXEL, TRIM, TRIM);
        }
    }

    final void inner(Vec3[] high, Vec3[] low, int side) {
        int next = (side + 1) % 8;
        quad(sprites.plate, 16, high[next], low[next], low[side], high[side], 1, 1, 15, 15, INSIDE, null);
    }

    /** Smooth sheet without the sprite's dark rim. */
    final void plate(Vec3 a, Vec3 b, Vec3 c, Vec3 d, @Nullable BlockPos cover) {
        quad(sprites.plate, 16, a, b, c, d, 1, 1, 15, 15, colour, cover);
    }

    /** Trim all the way round, one tile per block of length. */
    final void around(Vec3[] upper, Vec3[] lower, float v1) {
        for (int side = 0; side < 8; side++) {
            int next = (side + 1) % 8;
            double length = Math.max(lower[side].distanceTo(lower[next]), upper[side].distanceTo(upper[next]));
            int tiles = Math.max(1, Mth.ceil(length - 0.25));
            float u = (float) Math.min(16, 16 * length / tiles);
            for (int i = 0; i < tiles; i++) {
                double from = (double) i / tiles, to = (i + 1.0) / tiles;
                quad(sprites.trim, 32, upper[side].lerp(upper[next], from), lower[side].lerp(lower[next], from), lower[side].lerp(lower[next], to),
                        upper[side].lerp(upper[next], to), 0, TRIM, u, v1, WHITE, null);
            }
        }
    }

    /** A block on {@code side}, {@code along} from its middle, standing {@code from} to {@code to} off the wall. */
    final void box(int side, float along, float half, float low, float high, float from, float to, float u, float v) {
        Vec3 normal = normal(side), right = right(normal);
        double wall = wall(side);
        Vec3 left = right.scale(along - half), end = right.scale(along + half), back = normal.scale(wall + from), front = normal.scale(wall + to);
        Vec3 a = back.add(left), b = front.add(left), c = front.add(end), d = back.add(end), bottom = new Vec3(0, low, 0), top = new Vec3(0, high, 0);
        float u1 = u + 32 * half, v1 = Math.min(v + 16, v + 16 * (high - low)), deep = 16 * (to - from);
        quad(sprites.trim, 32, b.add(top), b.add(bottom), c.add(bottom), c.add(top), u, v, u1, v1, WHITE, null);
        quad(sprites.trim, 32, a.add(top), a.add(bottom), b.add(bottom), b.add(top), u, v, u + deep, v1, WHITE, null);
        quad(sprites.trim, 32, c.add(top), c.add(bottom), d.add(bottom), d.add(top), u, v, u + deep, v1, WHITE, null);
        quad(sprites.trim, 32, a.add(top), b.add(top), c.add(top), d.add(top), u, v, u1, v + deep, WHITE, null);
        quad(sprites.trim, 32, b.add(bottom), a.add(bottom), d.add(bottom), c.add(bottom), u, v, u1, v + deep, WHITE, null);
    }

    static Vec3 normal(int side) {
        double angle = -Math.PI / 4 * side;
        return new Vec3(Math.sin(angle), 0, -Math.cos(angle));
    }

    final double wall(int side) {
        return side % 2 == 1 ? slant : width;
    }

    /** To the right for someone who looks at a wall with {@code normal}. */
    static Vec3 right(Vec3 normal) {
        return new Vec3(normal.z, 0, -normal.x);
    }

    /** Corners from the upper left one, counterclockwise. Shaded as the game shades block faces, blended by direction. */
    final void quad(TextureAtlasSprite sprite, float size, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float v0, float u1, float v1, int colour,
                      @Nullable BlockPos cover) {
        Vec3 normal = c.subtract(a).cross(d.subtract(b)).normalize(), middle = a.add(b).add(c).add(d).scale(0.25);
        double shade = normal.x * normal.x * 0.6 + normal.z * normal.z * 0.8 + normal.y * normal.y * (normal.y > 0 ? 1 : 0.5);
        int corner = middle.x < 0 ? middle.z < 0 ? 0 : 1 : middle.z < 0 ? 3 : 2;
        int zone = middle.y >= height ? 4 * height : 4 * Mth.clamp((int) middle.y, 0, height - 1) + corner;
        Vec3[] corners = { a, b, c, d };
        float[] rise = new float[4];
        for (int i = 0; i < 4; i++) rise[i] = (float) corners[i].y / height;
        Direction facing = Direction.getNearest(normal.x, normal.y, normal.z);
        out.add(new Face(bake(sprite, size, corners, u0, v0, u1, v1, facing), cold ? null : bake(sprites.white, 16, corners, 4, 4, 12, 12, facing),
                (float) shade * FastColor.ARGB32.red(colour) / 255, (float) shade * FastColor.ARGB32.green(colour) / 255,
                (float) shade * FastColor.ARGB32.blue(colour) / 255, rise, zone, cover));
    }

    private static BakedQuad bake(TextureAtlasSprite sprite, float size, Vec3[] corners, float u0, float v0, float u1, float v1, Direction facing) {
        QuadBakingVertexConsumer baker = new QuadBakingVertexConsumer();
        baker.setSprite(sprite);
        baker.setDirection(facing);
        for (int i = 0; i < 4; i++) {
            baker.addVertex((float) corners[i].x, (float) corners[i].y, (float) corners[i].z).setColor(-1)
                    .setUv(sprite.getU((i < 2 ? u0 : u1) / size), sprite.getV((i == 0 || i == 3 ? v0 : v1) / size))
                    .setNormal(facing.getStepX(), facing.getStepY(), facing.getStepZ());
        }
        return baker.bakeQuad();
    }
}
