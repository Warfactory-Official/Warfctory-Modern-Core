package com.norwood.wfcore.integration.combinedassault.drone;

import com.wf.wflib.build.api.Blueprint;
import net.minecraft.core.Vec3i;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.Rotation;

/** A building at no more than {@link #SIDE} cells a side, one bit each: what a screen draws, whatever its size. */
record BlueprintSketch(int x, int y, int z, byte[] bits) {

    private static final int SIDE = 32;
    static final BlueprintSketch EMPTY = new BlueprintSketch(0, 0, 0, new byte[0]);

    static BlueprintSketch of(Blueprint building) {
        Vec3i size = building.size();
        int step = Math.ceilDiv(Math.max(size.getX(), Math.max(size.getY(), size.getZ())), SIDE);
        BlueprintSketch sketch = sized(Math.ceilDiv(size.getX(), step), Math.ceilDiv(size.getY(), step), Math.ceilDiv(size.getZ(), step));
        for (int y = 0; y < size.getY(); y++) {
            for (int z = 0; z < size.getZ(); z++) {
                for (int x = 0; x < size.getX(); x++) {
                    if (!building.at(x, y, z).isAir()) {
                        sketch.set(x / step, y / step, z / step);
                    }
                }
            }
        }
        return sketch;
    }

    static BlueprintSketch box(Vec3i size) {
        int step = Math.ceilDiv(Math.max(size.getX(), Math.max(size.getY(), size.getZ())), SIDE);
        BlueprintSketch sketch = sized(Math.ceilDiv(size.getX(), step), Math.ceilDiv(size.getY(), step), Math.ceilDiv(size.getZ(), step));
        java.util.Arrays.fill(sketch.bits, (byte) -1);
        return sketch;
    }

    private static BlueprintSketch sized(int x, int y, int z) {
        return new BlueprintSketch(x, y, z, new byte[Math.ceilDiv(x * y * z, 8)]);
    }

    private int index(int cx, int cy, int cz) {
        return (cy * z + cz) * x + cx;
    }

    private void set(int cx, int cy, int cz) {
        int i = index(cx, cy, cz);
        bits[i >> 3] |= (byte) (1 << (i & 7));
    }

    boolean at(int cx, int cy, int cz) {
        if (cx < 0 || cy < 0 || cz < 0 || cx >= x || cy >= y || cz >= z) {
            return false;
        }
        int i = index(cx, cy, cz);
        return (bits[i >> 3] >> (i & 7) & 1) != 0;
    }

    BlueprintSketch turned(Rotation way) {
        boolean swap = way == Rotation.CLOCKWISE_90 || way == Rotation.COUNTERCLOCKWISE_90;
        BlueprintSketch out = sized(swap ? z : x, y, swap ? x : z);
        for (int cy = 0; cy < y; cy++) {
            for (int cz = 0; cz < z; cz++) {
                for (int cx = 0; cx < x; cx++) {
                    if (at(cx, cy, cz)) {
                        switch (way) {
                            case NONE -> out.set(cx, cy, cz);
                            case CLOCKWISE_90 -> out.set(z - 1 - cz, cy, cx);
                            case CLOCKWISE_180 -> out.set(x - 1 - cx, cy, z - 1 - cz);
                            case COUNTERCLOCKWISE_90 -> out.set(cz, cy, x - 1 - cx);
                        }
                    }
                }
            }
        }
        return out;
    }

    void write(FriendlyByteBuf buf) {
        buf.writeByte(x);
        buf.writeByte(y);
        buf.writeByte(z);
        buf.writeByteArray(bits);
    }

    static BlueprintSketch read(FriendlyByteBuf buf) {
        return new BlueprintSketch(buf.readByte(), buf.readByte(), buf.readByte(), buf.readByteArray(SIDE * SIDE * SIDE / 8));
    }
}
