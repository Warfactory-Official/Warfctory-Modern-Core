package com.norwood.wfcore.power.climate;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorTestRig;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class ClimateGameTest {

    @GameTest(template = ReactorTestRig.ARENA, batch = "power_climate_biome")
    public static void ambientFollowsTheBiome(GameTestHelper helper) {
        BlockPos at = new BlockPos(20, 3, 8);
        check(helper, at, 19);
        ClimateTestBiomes.paint(helper, at, Biomes.SNOWY_PLAINS);
        check(helper, at, -5);
        ClimateTestBiomes.paint(helper, at, Biomes.DESERT);
        check(helper, at, 55);
        ClimateTestBiomes.paint(helper, at, Biomes.PLAINS);
        check(helper, at, 19);
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "power_climate_ground")
    public static void steamFollowsTheGround(GameTestHelper helper) {
        double[][] cases = { { 0, 0, 1 }, { 10, 10, 1 }, { 20, 0, 0.97 }, { 35, 0, 0.925 }, { 60, 0, 0.85 }, { 300, 0, 0.85 }, { 60, 180, 0.85 }, { 0, 50, 1.025 }, { 5, 200, 1.05 }, { 0, -90, 1 } };
        for (double[] at : cases) {
            double steam = Ground.steam((int) at[0], (int) at[1]);
            helper.assertTrue(Math.abs(steam - at[2]) < 1e-9, "steam " + steam + " at depth " + at[0] + ", " + at[1] + " over the sea");
        }
        BlockPos here = helper.absolutePos(new BlockPos(8, 2, 8));
        helper.assertTrue(Ground.steam(helper.getLevel(), here) == 1, "loses steam on flat ground: " + Ground.steam(helper.getLevel(), here));
        helper.succeed();
    }

    private static void check(GameTestHelper helper, BlockPos at, double expected) {
        double ambient = Climate.ambient(helper.getLevel(), helper.absolutePos(at));
        helper.assertTrue(Math.abs(ambient - expected) < 0.01, "ambient " + ambient + " expected " + expected);
    }
}
