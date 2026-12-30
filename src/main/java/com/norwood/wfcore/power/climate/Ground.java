package com.norwood.wfcore.power.climate;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

import com.wf.wflib.world.api.RockLayers;

import java.util.Arrays;
import java.util.Optional;

/** Height of the land over a machine; the hole it stands in and the roof over it do not count. */
public final class Ground {

    private static final int AROUND = 16, POINTS = 8;

    private Ground() {}

    /**
     * Steam out of the same heat at {@code pos}: less below the ground, a little more on a hill, 1 outside the overworld.
     */
    public static double steam(ServerLevel level, BlockPos pos) {
        if (level.dimension() != Level.OVERWORLD) return 1;
        return steam(surface(level, pos) - pos.getY(), pos.getY() - sea(level));
    }

    /** {@link Level#getSeaLevel} is 63 in every overworld of the stock game. */
    private static int sea(ServerLevel level) {
        return level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator noise ? noise.getSeaLevel() : level.getSeaLevel();
    }

    static double steam(int depth, int overSea) {
        double from = ClimateSettings.DEPTH_FREE.get();
        if (depth > from) return 1 - ClimateSettings.DEPTH_LOSS.get() * share(depth, from, ClimateSettings.DEPTH_FULL.get());
        return 1 + ClimateSettings.HILL_GAIN.get() * share(overSea, ClimateSettings.HILL_FROM.get(), ClimateSettings.HILL_FULL.get());
    }

    private static double share(double value, double from, double to) {
        return Math.clamp((value - from) / (to - from), 0.0, 1.0);
    }

    private static int surface(ServerLevel level, BlockPos pos) {
        if (level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator) {
            Optional<RockLayers> rock = level.registryAccess().registry(RockLayers.REGISTRY).flatMap(all -> RockLayers.of(level));
            if (rock.isPresent()) return Mth.floor(RockLayers.column(rock.get().surface(level.getChunkSource().randomState()), pos.getX(), pos.getZ()));
        }
        int[] heights = new int[POINTS];
        int known = 0;
        for (int i = 0; i < POINTS; i++) {
            double turn = Math.TAU * i / POINTS;
            BlockPos at = pos.offset((int) Math.round(AROUND * Math.cos(turn)), 0, (int) Math.round(AROUND * Math.sin(turn)));
            if (level.hasChunkAt(at)) heights[known++] = level.getHeight(Heightmap.Types.OCEAN_FLOOR, at.getX(), at.getZ());
        }
        if (known == 0) return pos.getY();
        Arrays.sort(heights, 0, known);
        return heights[known / 2];
    }
}
