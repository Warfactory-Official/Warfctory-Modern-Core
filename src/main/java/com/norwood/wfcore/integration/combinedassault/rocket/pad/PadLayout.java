package com.norwood.wfcore.integration.combinedassault.rocket.pad;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One structure of the launch site, from {@code /wfcore_layouts}. Cells {@code (x, y, z)}: x east, y up, z south,
 * for a controller facing {@link #FRONT}; other facings turn about the controller.
 */
final class PadLayout {

    static final Direction FRONT = Direction.WEST;
    static final char ANY = ' ', AIR = '.';
    /** Added by {@link #walk}: air or walkway. */
    static final char WALK = 'w';

    static final PadLayout PAD = read("pad"), TOWER = read("tower"), MAST = read("mast");

    /** Lowest corner and size. */
    final BlockPos min, size;
    final BlockPos controller;
    private final char[][][] cells;
    private final Map<String, Character> roles = new HashMap<>();
    private final JsonObject json;

    private PadLayout(JsonObject json) {
        this.json = json;
        min = pos(json.getAsJsonArray("min"));
        controller = pos(json.getAsJsonArray("controller"));
        JsonArray layers = json.getAsJsonArray("layers");
        int height = layers.size();
        int depth = layers.get(0).getAsJsonObject().getAsJsonArray("rows").size();
        int width = layers.get(0).getAsJsonObject().getAsJsonArray("rows").get(0).getAsString().length();
        size = new BlockPos(width, height, depth);
        cells = new char[height][depth][];
        for (int y = 0; y < height; y++) {
            JsonArray rows = layers.get(y).getAsJsonObject().getAsJsonArray("rows");
            for (int z = 0; z < depth; z++) {
                cells[y][z] = rows.get(z).getAsString().toCharArray();
            }
        }
        json.getAsJsonObject("key").entrySet().forEach(e -> roles.put(e.getValue().getAsString(), e.getKey().charAt(0)));
    }

    private static PadLayout read(String name) {
        String path = "/wfcore_layouts/" + name + ".json";
        try (Reader in = new InputStreamReader(Objects.requireNonNull(PadLayout.class.getResourceAsStream(path), path), StandardCharsets.UTF_8)) {
            return new PadLayout(JsonParser.parseReader(in).getAsJsonObject());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static BlockPos pos(JsonArray xyz) {
        return new BlockPos(xyz.get(0).getAsInt(), xyz.get(1).getAsInt(), xyz.get(2).getAsInt());
    }

    JsonObject json() {
        return json;
    }

    char at(int x, int y, int z) {
        return cells[y - min.getY()][z - min.getZ()][x - min.getX()];
    }

    char role(String name) {
        return Objects.requireNonNull(roles.get(name), name);
    }

    /** Cells of any of these roles. */
    List<BlockPos> cells(String... names) {
        StringBuilder wanted = new StringBuilder();
        for (String name : names) {
            wanted.append(role(name));
        }
        return find(wanted.toString());
    }

    List<BlockPos> cells(JsonArray names) {
        return cells(names.asList().stream().map(JsonElement::getAsString).toArray(String[]::new));
    }

    private List<BlockPos> find(String chars) {
        List<BlockPos> out = new ArrayList<>();
        for (int y = 0; y < size.getY(); y++) {
            for (int z = 0; z < size.getZ(); z++) {
                for (int x = 0; x < size.getX(); x++) {
                    if (chars.indexOf(cells[y][z][x]) >= 0) {
                        out.add(min.offset(x, y, z));
                    }
                }
            }
        }
        return out;
    }

    /** Marks a cell of the pattern {@link #WALK}; must be air. */
    void walk(BlockPos cell) {
        char[] row = cells[cell.getY() - min.getY()][cell.getZ() - min.getZ()];
        int x = cell.getX() - min.getX();
        if (row[x] != AIR && row[x] != WALK) {
            throw new IllegalStateException("walk cell " + cell + " holds " + row[x]);
        }
        row[x] = WALK;
    }

    /** Slices of {@code start(BACK, UP, RIGHT)}: {@code [x][y]}, z falling along each string. */
    String[][] slices() {
        String[][] slices = new String[size.getX()][size.getY()];
        char[] row = new char[size.getZ()];
        for (int x = 0; x < size.getX(); x++) {
            for (int y = 0; y < size.getY(); y++) {
                for (int z = 0; z < size.getZ(); z++) {
                    row[size.getZ() - 1 - z] = cells[y][z][x];
                }
                slices[x][y] = new String(row);
            }
        }
        return slices;
    }

    static Rotation turn(Direction front) {
        return switch (front) {
            case WEST -> Rotation.NONE;
            case NORTH -> Rotation.CLOCKWISE_90;
            case EAST -> Rotation.CLOCKWISE_180;
            case SOUTH -> Rotation.COUNTERCLOCKWISE_90;
            default -> throw new IllegalArgumentException(front.toString());
        };
    }

    /** World position of a cell. */
    BlockPos world(BlockPos controllerAt, Direction front, BlockPos cell) {
        return controllerAt.offset(cell.subtract(controller).rotate(turn(front)));
    }

    AABB bounds(BlockPos controllerAt, Direction front) {
        return AABB.encapsulatingFullBlocks(world(controllerAt, front, min), world(controllerAt, front, min.offset(size).offset(-1, -1, -1)));
    }
}
