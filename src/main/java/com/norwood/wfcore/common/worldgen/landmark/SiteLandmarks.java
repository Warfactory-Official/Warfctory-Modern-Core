package com.norwood.wfcore.common.worldgen.landmark;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import com.norwood.wfcore.common.deposit.DepositType;
import com.norwood.wfcore.common.deposit.WFDeposits;
import com.norwood.wfcore.integration.wflib.world.GtAllocationSystems;
import com.wf.wflib.world.api.AllocationIndex;
import com.wf.wflib.world.api.AllocationIndexManager;
import com.wf.wflib.world.api.AllocationSystem;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Looks up the {@link SiteLandmark} of exact-count and painted sites, known or not. */
public final class SiteLandmarks {

    private static final List<AllocationSystem> SYSTEMS = List.of(GtAllocationSystems.DEPOSIT,
            GtAllocationSystems.BEDROCK_FLUID);

    public record Site(SiteLandmark look, String target) {}

    private SiteLandmarks() {}

    @Nullable
    public static Site at(ServerLevel level, int chunkX, int chunkZ) {
        AllocationIndex index = AllocationIndexManager.get(level);
        for (AllocationSystem system : SYSTEMS) {
            List<AllocationIndex.Pick> picks = index.picks(system, chunkX, chunkZ);
            if (picks == null) {
                continue;
            }
            for (AllocationIndex.Pick pick : picks) {
                if (pick.target().isEmpty() || pick.quota() < 0 && !pick.painted()) {
                    continue;
                }
                SiteLandmark look = of(level, pick.target());
                if (look != null && chosen(level.getSeed(), system.liveGrid(), look.perCell(), chunkX, chunkZ)) {
                    return new Site(look, pick.target());
                }
            }
        }
        return null;
    }

    @Nullable
    public static SiteLandmark of(ServerLevel level, String target) {
        return level.registryAccess().registryOrThrow(SiteLandmark.KEY).stream()
                .filter(l -> l.targets().contains(target)).findFirst().orElse(null);
    }

    private static boolean chosen(long seed, int grid, int perCell, int chunkX, int chunkZ) {
        if (grid <= 1) {
            return true;
        }
        RandomSource random = RandomSource.create(seed ^ BlockPos.asLong(Math.floorDiv(chunkX, grid), 71,
                Math.floorDiv(chunkZ, grid)));
        int here = Math.floorMod(chunkZ, grid) * grid + Math.floorMod(chunkX, grid);
        for (int i = 0; i < perCell; i++) {
            if (random.nextInt(grid * grid) == here) {
                return true;
            }
        }
        return false;
    }

    /** Live tree about to grow on patch ground during worldgen. */
    public static boolean refusesTree(WorldGenLevel level, BlockPos pos) {
        var ground = level.getBlockState(pos.below());
        if (ground.is(Blocks.GRASS_BLOCK) || ground.isAir()) {
            return false;
        }
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        for (int x = cx - 1; x <= cx + 1; x++) {
            for (int z = cz - 1; z <= cz + 1; z++) {
                if (at(level.getLevel(), x, z) != null) {
                    return true;
                }
            }
        }
        return false;
    }

    static String material(SiteLandmark look, String target) {
        return look.material().orElseGet(() -> {
            DepositType type = WFDeposits.get(ResourceLocation.parse(target));
            return type == null || type.prospectorMaterial() == null ? "" : type.prospectorMaterial();
        });
    }

    /** Runs in the site's own chunk; patches reach into the eight around it. */
    public static final class LandmarkFeature extends Feature<NoneFeatureConfiguration> {

        public LandmarkFeature() {
            super(NoneFeatureConfiguration.CODEC);
        }

        @Override
        public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
            BlockPos origin = ctx.origin();
            Site site = at(ctx.level().getLevel(), origin.getX() >> 4, origin.getZ() >> 4);
            return site != null && new LandmarkPlacer(ctx.level(), ctx.random(), site.look(), site.target(),
                    (origin.getX() & ~15) + LandmarkPlacer.CENTRE, (origin.getZ() & ~15) + LandmarkPlacer.CENTRE).place();
        }
    }
}
