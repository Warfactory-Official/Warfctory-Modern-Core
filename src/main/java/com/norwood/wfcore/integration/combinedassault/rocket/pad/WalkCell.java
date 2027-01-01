package com.norwood.wfcore.integration.combinedassault.rocket.pad;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A tower layout cell that is solid while the parts are deployed: a floor at its top face, or guard walls on
 * {@code guards} (layout directions).
 */
record WalkCell(BlockPos cell, boolean floor, Set<Direction> guards) {

    static final List<WalkCell> ALL = read();

    /** Walls reach over a jump, as fences. */
    private static final double WALL = 24, THICK = 2;

    private static List<WalkCell> read() {
        List<WalkCell> floors = new ArrayList<>();
        Map<BlockPos, Set<Direction>> walls = new LinkedHashMap<>();
        for (JsonElement part : PadLayout.TOWER.json().getAsJsonArray("dynamic")) {
            JsonObject walkway = part.getAsJsonObject();
            for (JsonElement cell : walkway.getAsJsonArray("floor_cells")) {
                floors.add(new WalkCell(PadLayout.pos(cell.getAsJsonArray()), true, Set.of()));
            }
            for (JsonElement face : walkway.getAsJsonArray("guard_faces")) {
                JsonArray at = face.getAsJsonArray();
                walls.computeIfAbsent(PadLayout.pos(at), p -> EnumSet.noneOf(Direction.class)).add(Direction.byName(at.get(3).getAsString()));
            }
        }
        walls.forEach((cell, guards) -> floors.add(new WalkCell(cell, false, guards)));
        return List.copyOf(floors);
    }

    /** {@code front}: the tower's facing. */
    VoxelShape shape(Direction front) {
        if (floor) {
            return Block.box(0, 14, 0, 16, 16, 16);
        }
        VoxelShape shape = Shapes.empty();
        for (Direction guard : guards) {
            shape = Shapes.or(shape, switch (PadLayout.turn(front).rotate(guard)) {
                case NORTH -> Block.box(0, 0, 0, 16, WALL, THICK);
                case SOUTH -> Block.box(0, 0, 16 - THICK, 16, WALL, 16);
                case WEST -> Block.box(0, 0, 0, THICK, WALL, 16);
                case EAST -> Block.box(16 - THICK, 0, 0, 16, WALL, 16);
                default -> throw new IllegalStateException();
            });
        }
        return shape;
    }
}
