package com.norwood.wfcore.power.climate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.world.level.biome.Biome;

/** Repaints the biome around a game test machine; tests put {@code Biomes.PLAINS} back. */
public final class ClimateTestBiomes {

    private ClimateTestBiomes() {}

    public static void paint(GameTestHelper helper, BlockPos around, ResourceKey<Biome> biome) {
        var holder = helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(biome);
        FillBiomeCommand.fill(helper.getLevel(), helper.absolutePos(around.offset(-12, -3, -12)),
                helper.absolutePos(around.offset(12, 8, 12)), holder).ifRight(error -> helper.fail(error.getMessage()));
    }
}
