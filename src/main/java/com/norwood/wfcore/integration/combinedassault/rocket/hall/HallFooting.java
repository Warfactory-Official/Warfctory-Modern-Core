package com.norwood.wfcore.integration.combinedassault.rocket.hall;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What is solid of the stair, the deck rail and the rail's end caps, cut into block cells. Hall coordinates. */
final class HallFooting {

    private static final double WALL = 1.5, THICK = 0.125;
    private static final double FLOOR = 1, DECK = 5, EDGE = RocketHall.WIDTH - 3;
    private static final double STAIR_Z = 19.3125, STAIR_OUT = EDGE - 1.375, STAIR_LOW = EDGE - 1.25, STAIR_HIGH = EDGE - 0.125;
    private static final double GATE_FROM = STAIR_Z + 3.75, GATE_TO = STAIR_Z + 5.6;
    private static final int STEPS = 15, SIDE_RAIL = 11;

    private static final List<Map<BlockPos, Integer>> HALLS = new ArrayList<>();
    /** Boxes within one cell. */
    static final List<List<AABB>> SHAPES;

    static {
        SHAPES = new ArrayList<>();
        Map<List<AABB>, Integer> known = new LinkedHashMap<>();
        for (int bays = RocketHall.SOYUZ_BAYS; bays <= RocketHall.MOST_BAYS; bays++) {
            Map<BlockPos, Integer> cells = new LinkedHashMap<>();
            cut(bays).forEach((cell, boxes) -> cells.put(cell, known.computeIfAbsent(boxes, b -> {
                SHAPES.add(b);
                return SHAPES.size() - 1;
            })));
            HALLS.add(cells);
        }
    }

    private static final VoxelShape[][] CUT = new VoxelShape[4][SHAPES.size()];

    private static Map<BlockPos, List<AABB>> cut(int bays) {
        double length = bays * RocketHall.BAY + 1;
        List<AABB> solid = new ArrayList<>();
        for (int i = 0; i < STEPS; i++) {
            double top = FLOOR + (4 * i + 4) / 16.0, from = STAIR_Z + 4 * i / 16.0, to = STAIR_Z + (4 * i + 4) / 16.0;
            solid.add(new AABB(STAIR_LOW, top - 1.5 / 16, from, STAIR_HIGH, top, to + 1 / 16.0));
            solid.add(new AABB(STAIR_OUT, top, from, STAIR_LOW, top + WALL, to));
            if (i < SIDE_RAIL) {
                solid.add(new AABB(STAIR_HIGH, top, from, EDGE, top + WALL, to));
            }
        }
        solid.add(new AABB(STAIR_LOW, DECK - 0.125, GATE_FROM, EDGE, DECK, GATE_TO));
        solid.add(new AABB(STAIR_OUT, DECK, GATE_FROM, STAIR_LOW, DECK + WALL, GATE_TO));
        solid.add(new AABB(STAIR_LOW, DECK, GATE_TO - THICK, EDGE, DECK + WALL, GATE_TO));
        solid.add(new AABB(EDGE, DECK, 0, EDGE + THICK, DECK + WALL, GATE_FROM));
        solid.add(new AABB(EDGE, DECK, GATE_TO, EDGE + THICK, DECK + WALL, length));
        solid.add(new AABB(EDGE, DECK, 0, EDGE + 2, DECK + WALL, THICK));
        solid.add(new AABB(EDGE, DECK, length - THICK, EDGE + 2, DECK + WALL, length));

        Map<BlockPos, List<AABB>> cells = new LinkedHashMap<>();
        for (AABB box : solid) {
            int row = (int) Math.floor(box.minY);
            for (int column = (int) Math.floor(box.minX); column < box.maxX; column++) {
                for (int slice = (int) Math.floor(box.minZ); slice < box.maxZ; slice++) {
                    AABB part = new AABB(Math.max(0, box.minX - column), box.minY - row, Math.max(0, box.minZ - slice),
                            Math.min(1, box.maxX - column), box.maxY - row, Math.min(1, box.maxZ - slice));
                    cells.computeIfAbsent(new BlockPos(column, row, slice), c -> new ArrayList<>()).add(part);
                }
            }
        }
        return cells;
    }


    /** Shape {@code index} in the block it stands in, for a hall running {@code along}. */
    static VoxelShape shape(int index, Direction along) {
        VoxelShape shape = CUT[along.get2DDataValue()][index];
        return shape != null ? shape : (CUT[along.get2DDataValue()][index] = build(index, along));
    }

    private static VoxelShape build(int index, Direction along) {
        HallFrame frame = new HallFrame(BlockPos.ZERO, along);
        Vec3 one = frame.world(Vec3.ZERO), other = frame.world(new Vec3(1, 0, 1));
        double x = Math.min(one.x, other.x), z = Math.min(one.z, other.z), y = one.y;
        VoxelShape out = Shapes.empty();
        for (AABB box : SHAPES.get(index)) {
            Vec3 low = frame.world(new Vec3(box.minX, box.minY, box.minZ)), high = frame.world(new Vec3(box.maxX, box.maxY, box.maxZ));
            out = Shapes.or(out, Shapes.box(Math.min(low.x, high.x) - x, low.y - y, Math.min(low.z, high.z) - z,
                    Math.max(low.x, high.x) - x, high.y - y, Math.max(low.z, high.z) - z));
        }
        return out;
    }

    /** Fills the free cells of a hall of {@code bays}; 0 clears them all. */
    static void lay(ServerLevel level, HallFrame frame, int bays) {
        if (bays == 0) {
            HALLS.forEach(hall -> hall.keySet().forEach(cell -> {
                BlockPos at = block(frame, cell);
                if (level.getBlockState(at).is(RocketHall.FOOTING.get())) {
                    level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }));
            return;
        }
        HALLS.get(bays - RocketHall.SOYUZ_BAYS).forEach((cell, index) -> {
            BlockPos at = block(frame, cell);
            if (level.getBlockState(at).isAir() || level.getBlockState(at).is(RocketHall.FOOTING.get())) {
                level.setBlock(at, HallFootingBlock.state(index, frame.along()), Block.UPDATE_CLIENTS);
            }
        });
    }

    private static BlockPos block(HallFrame frame, BlockPos cell) {
        return BlockPos.containing(frame.world(new Vec3(cell.getX() + 0.5, cell.getY() + 0.5, cell.getZ() + 0.5)));
    }
}
