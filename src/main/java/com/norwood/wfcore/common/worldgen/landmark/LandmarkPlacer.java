package com.norwood.wfcore.common.worldgen.landmark;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import com.norwood.wfcore.common.block.GasVentBlock;
import com.norwood.wfcore.common.data.WFBlocks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One {@link SiteLandmark} on the terrain around a centre. */
final class LandmarkPlacer {

    /** Centre in its chunk: beside the deposit in the chunk corner, {@link #REACH} still inside the 3x3 chunks. */
    static final int CENTRE = 5;
    static final int REACH = 21;
    private static final int SIDE = 2 * REACH + 1;
    private static final int NONE = Integer.MIN_VALUE;
    private static final int MAX_RISE = 7;
    private static final int MAX_BANK = 3;

    private record Patch(double x, double z, double radius) {}

    private final WorldGenLevel level;
    private final RandomSource random;
    private final SiteLandmark look;
    private final int cx;
    private final int cz;
    private final String material;
    private final String name;
    private final int noise;
    private final int[] ground = new int[SIDE * SIDE];
    private final List<Patch> patches = new ArrayList<>();
    private final Map<String, BlockState> states = new HashMap<>();
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

    LandmarkPlacer(WorldGenLevel level, RandomSource random, SiteLandmark look, String target, int cx, int cz) {
        this.level = level;
        this.random = random;
        this.look = look;
        this.cx = cx;
        this.cz = cz;
        this.material = SiteLandmarks.material(look, target);
        this.name = ResourceLocation.parse(target).getPath().replaceFirst("_deposit$", "");
        this.noise = random.nextInt();
    }

    boolean place() {
        if (!survey()) {
            return false;
        }
        int count = look.patches().count().count(random);
        for (int i = 0; i < count; i++) {
            double radius = look.patches().radius().roll(random);
            double angle = random.nextDouble() * Mth.TWO_PI;
            double away = i == 0 ? 0 : Math.min(look.patches().spread() * Math.sqrt(0.2 + 0.8 * random.nextDouble()),
                    REACH - 1.3 * radius);
            patches.add(new Patch(Math.cos(angle) * away, Math.sin(angle) * away, radius));
        }
        rings();
        look.pool().ifPresent(p -> patches.forEach(patch -> pool(p, patch)));
        look.rocks().ifPresent(this::rocks);
        look.deadTrees().ifPresent(this::deadTrees);
        look.vents().ifPresent(this::vents);
        return true;
    }

    /** Natural ground per column, plants and trees of finished neighbour chunks looked through. */
    private boolean survey() {
        Arrays.fill(ground, NONE);
        List<Integer> heights = new ArrayList<>();
        for (int dz = -REACH; dz <= REACH; dz++) {
            for (int dx = -REACH; dx <= REACH; dx++) {
                int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, cx + dx, cz + dz) - 1;
                while (y > level.getMinBuildHeight() && cover(state(dx, y, dz))) {
                    y--;
                }
                if (natural(state(dx, y, dz))) {
                    ground[slot(dx, dz)] = y;
                    heights.add(y);
                }
            }
        }
        if (heights.size() < ground.length / 3) {
            return false;
        }
        heights.sort(null);
        int middle = heights.get(heights.size() / 2);
        for (int i = 0; i < ground.length; i++) {
            if (Math.abs(ground[i] - (long) middle) > MAX_RISE) {
                ground[i] = NONE;
            }
        }
        return true;
    }

    private static boolean cover(BlockState s) {
        return s.isAir() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) ||
                s.canBeReplaced() && s.getFluidState().isEmpty() || s.is(BlockTags.FLOWERS);
    }

    private static boolean natural(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) ||
                s.is(BlockTags.TERRACOTTA) || s.is(Blocks.GRAVEL) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.SANDSTONE) ||
                s.is(Blocks.CALCITE);
    }

    private void rings() {
        SiteLandmark.Cracks cracks = look.cracks().orElse(null);
        for (int dz = -REACH; dz <= REACH; dz++) {
            for (int dx = -REACH; dx <= REACH; dx++) {
                if (ground[slot(dx, dz)] == NONE) {
                    continue;
                }
                double e = edge(dx, dz);
                for (SiteLandmark.Ring ring : look.rings()) {
                    if (e > ring.to()) {
                        continue;
                    }
                    if (random.nextDouble() < ring.chance()) {
                        clear(dx, dz);
                        for (int i = 0; i < ring.sink(); i++) {
                            set(dx, ground[slot(dx, dz)]--, dz, Blocks.AIR.defaultBlockState());
                        }
                        boolean joint = cracks != null && e <= cracks.to() && joint(dx, dz, cracks.size());
                        set(dx, ground[slot(dx, dz)], dz, joint ? state(cracks.block()) : pick(ring.ground()));
                        if (!ring.plants().isEmpty() && random.nextDouble() < ring.plantChance()) {
                            BlockState plant = pick(ring.plants());
                            int y = ground[slot(dx, dz)] + 1;
                            if (plant.canSurvive(level, pos.set(cx + dx, y, cz + dz))) {
                                set(dx, y, dz, plant);
                            }
                        }
                    }
                    break;
                }
            }
        }
    }

    private void pool(SiteLandmark.Pool pool, Patch patch) {
        List<int[]> wet = new ArrayList<>();
        int surface = Integer.MAX_VALUE;
        int highest = NONE;
        int r = Mth.ceil(patch.radius * 1.3 * pool.to());
        int px = Mth.floor(patch.x), pz = Mth.floor(patch.z);
        for (int dz = Math.max(pz - r, 1 - REACH); dz <= Math.min(pz + r, REACH - 1); dz++) {
            for (int dx = Math.max(px - r, 1 - REACH); dx <= Math.min(px + r, REACH - 1); dx++) {
                if (edge(patch, dx, dz) > pool.to()) {
                    continue;
                }
                for (int[] n : new int[][] { { 0, 0 }, { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
                    int y = ground[slot(dx + n[0], dz + n[1])];
                    if (y == NONE) {
                        return;
                    }
                    surface = Math.min(surface, y);
                    highest = Math.max(highest, y);
                }
                wet.add(new int[] { dx, dz });
            }
        }
        if (highest - (long) surface > MAX_BANK) {
            return;
        }
        BlockState liquid = state(pool.liquid());
        BlockState bed = state(pool.bed());
        for (int[] c : wet) {
            clear(c[0], c[1]);
            for (int y = ground[slot(c[0], c[1])]; y > surface; y--) {
                set(c[0], y, c[1], Blocks.AIR.defaultBlockState());
            }
            set(c[0], surface, c[1], liquid);
            set(c[0], surface - 1, c[1], bed);
            ground[slot(c[0], c[1])] = NONE;
        }
    }

    private void rocks(SiteLandmark.Rocks rocks) {
        int count = rocks.count().count(random);
        for (int i = 0; i < count; i++) {
            // Largest first, near the centre.
            double size = Mth.lerp((double) i / Math.max(1, count - 1), rocks.radius().max(), rocks.radius().min());
            double angle = random.nextDouble() * Mth.TWO_PI;
            double away = i == 0 ? 0 : 4 + 2 * random.nextDouble();
            int ox = (int) Math.round(Math.cos(angle) * away), oz = (int) Math.round(Math.sin(angle) * away);
            int base = ground[slot(ox, oz)];
            if (base == NONE) {
                continue;
            }
            double rx = size * (0.75 + 0.35 * random.nextDouble()), rz = size * (0.75 + 0.35 * random.nextDouble());
            double ry = size * (0.95 + 0.3 * random.nextDouble());
            int reach = Mth.ceil(size * 1.4);
            for (int x = ox - reach; x <= ox + reach; x++) {
                for (int z = oz - reach; z <= oz + reach; z++) {
                    int floor = ground[slot(x, z)];
                    for (int y = floor; floor != NONE && y <= base + reach + 1; y++) {
                        double d = Math.sqrt(Mth.square((x - ox) / rx) + Mth.square((y - base) / ry) +
                                Mth.square((z - oz) / rz));
                        if (d * (0.8 + 0.45 * hash(x * 3 + y, z * 5 - y)) < 1) {
                            set(x, y, z, pick(rocks.blocks()));
                        }
                    }
                }
            }
        }
    }

    private void deadTrees(SiteLandmark.DeadTrees trees) {
        BlockState log = state(trees.log());
        int left = trees.count().count(random);
        for (int tries = 0; left > 0 && tries < 60; tries++) {
            int dx = random.nextInt(2 * REACH - 1) - REACH + 1, dz = random.nextInt(2 * REACH - 1) - REACH + 1;
            double e = edge(dx, dz);
            int y = ground[slot(dx, dz)];
            if (e < 0.55 || e > 1.05 || y == NONE || !state(dx, y + 1, dz).canBeReplaced()) {
                continue;
            }
            int height = 3 + random.nextInt(4);
            for (int i = 1; i <= height; i++) {
                set(dx, y + i, dz, log);
            }
            if (height > 4) {
                Direction side = Direction.Plane.HORIZONTAL.getRandomDirection(random);
                set(dx + side.getStepX(), y + height - 1, dz + side.getStepZ(),
                        log.trySetValue(RotatedPillarBlock.AXIS, side.getAxis()));
            }
            left--;
        }
    }

    private void vents(SiteLandmark.Vents vents) {
        BlockState vent = WFBlocks.GAS_VENT.get().defaultBlockState();
        for (int i = 0; i < patches.size(); i++) {
            int dx = Mth.floor(patches.get(i).x), dz = Mth.floor(patches.get(i).z);
            int y = ground[slot(dx, dz)];
            if (y == NONE) {
                continue;
            }
            clear(dx, dz);
            boolean burning = i < vents.burning();
            if (burning) {
                set(dx, ++y, dz, vent);
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    int floor = ground[slot(dx + side.getStepX(), dz + side.getStepZ())];
                    for (int h = floor + 1; floor != NONE && h <= y; h++) {
                        set(dx + side.getStepX(), h, dz + side.getStepZ(), pick(vents.mound()));
                    }
                }
            }
            set(dx, y, dz, vent.setValue(GasVentBlock.LIT, burning));
        }
    }

    private double edge(int dx, int dz) {
        double e = Double.MAX_VALUE;
        for (Patch p : patches) {
            e = Math.min(e, edge(p, dx, dz));
        }
        return e;
    }

    private double edge(Patch p, int dx, int dz) {
        double grain = Math.max(2.5, p.radius / 2.4);
        return Math.sqrt(Mth.square(dx - p.x) + Mth.square(dz - p.z)) /
                (p.radius * (0.7 + 0.6 * smooth(dx / grain, dz / grain)));
    }

    private boolean joint(int dx, int dz, int size) {
        double a = Double.MAX_VALUE, b = Double.MAX_VALUE;
        int ix = Math.floorDiv(dx, size), iz = Math.floorDiv(dz, size);
        for (int i = ix - 1; i <= ix + 1; i++) {
            for (int j = iz - 1; j <= iz + 1; j++) {
                double d = Math.sqrt(Mth.square((i + 0.85 * hash(i, j)) * size - dx) +
                        Mth.square((j + 0.85 * hash(j, i + 97)) * size - dz));
                if (d < a) {
                    b = a;
                    a = d;
                } else if (d < b) {
                    b = d;
                }
            }
        }
        return b - a < 0.9;
    }

    private double smooth(double x, double z) {
        int ix = Mth.floor(x), iz = Mth.floor(z);
        double u = Mth.smoothstep(x - ix), v = Mth.smoothstep(z - iz);
        return Mth.lerp2(u, v, hash(ix, iz), hash(ix + 1, iz), hash(ix, iz + 1), hash(ix + 1, iz + 1));
    }

    private double hash(int x, int z) {
        int h = x * 374761393 + z * 668265263 + noise;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (double) 0x1000000;
    }

    private void clear(int dx, int dz) {
        int from = ground[slot(dx, dz)] + 1;
        for (int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, cx + dx, cz + dz) - 1; y >= from; y--) {
            set(dx, y, dz, Blocks.AIR.defaultBlockState());
        }
    }

    private static int slot(int dx, int dz) {
        return (dz + REACH) * SIDE + dx + REACH;
    }

    private BlockState pick(List<String> names) {
        return state(names.get(random.nextInt(names.size())));
    }

    private BlockState state(String block) {
        return states.computeIfAbsent(block, b -> {
            ResourceLocation id = ResourceLocation.parse(b.replace("{material}", material).replace("{name}", name));
            return BuiltInRegistries.BLOCK.getOptional(id)
                    .orElseThrow(() -> new IllegalStateException("site landmark: no block " + id)).defaultBlockState();
        });
    }

    private BlockState state(int dx, int y, int dz) {
        return level.getBlockState(pos.set(cx + dx, y, cz + dz));
    }

    private void set(int dx, int y, int dz, BlockState state) {
        level.setBlock(pos.set(cx + dx, y, cz + dz), state, 2);
    }
}
