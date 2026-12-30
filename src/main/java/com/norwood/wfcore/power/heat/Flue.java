package com.norwood.wfcore.power.heat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.VoxelShape;

import net.neoforged.neoforge.common.Tags;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

/** Where smoke goes from a chimney's mouth. */
final class Flue {

    /** Blocks of a hall so large that smoke thins out, and how far from the mouth it goes. */
    static final int LARGEST = 4096, REACH = 32;
    private static final Direction[] RISING = { Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST };

    private Flue() {}

    /** Smoke rises and spreads from {@code mouth} to the open sky, or into a hall too large to fill. */
    static boolean draws(Level level, BlockPos mouth) {
        if (open(level, mouth)) return true;
        LongOpenHashSet seen = new LongOpenHashSet();
        return spread(level, mouth, seen, RISING, true) || seen.size() >= LARGEST;
    }

    /** All that fills up below a roof when nothing {@link #draws}, nearest blocks first. */
    static LongOpenHashSet room(Level level, BlockPos mouth) {
        LongOpenHashSet room = new LongOpenHashSet();
        spread(level, mouth, room, Direction.values(), false);
        return room;
    }

    private static boolean spread(Level level, BlockPos mouth, LongOpenHashSet seen, Direction[] ways, boolean out) {
        LongArrayFIFOQueue next = new LongArrayFIFOQueue();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        seen.add(mouth.asLong());
        next.enqueue(mouth.asLong());
        while (!next.isEmpty() && seen.size() < LARGEST) {
            long from = next.dequeueLong();
            for (Direction way : ways) {
                at.set(from).move(way);
                if (Math.abs(at.getX() - mouth.getX()) > REACH || Math.abs(at.getZ() - mouth.getZ()) > REACH || seen.contains(at.asLong()) || !passes(level, at)) continue;
                if (open(level, at)) {
                    if (out) return true;
                    continue;
                }
                seen.add(at.asLong());
                next.enqueue(at.asLong());
            }
        }
        return false;
    }

    private static boolean open(Level level, BlockPos at) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()) <= at.getY();
    }

    /** Bars, fences and whatever is open let smoke through; slabs, stairs, panes and shut doors do not. */
    static boolean passes(Level level, BlockPos at) {
        if (!level.isLoaded(at)) return false;
        BlockState state = level.getBlockState(at);
        if (state.isAir()) return true;
        if (!state.getFluidState().isEmpty() || state.is(Tags.Blocks.GLASS_PANES)) return false;
        if (state.hasProperty(BlockStateProperties.OPEN)) return state.getValue(BlockStateProperties.OPEN);
        VoxelShape shape = state.getCollisionShape(level, at);
        if (shape.isEmpty()) return true;
        for (Direction side : Direction.values()) if (state.isFaceSturdy(level, at, side)) return false;
        return true;
    }
}
