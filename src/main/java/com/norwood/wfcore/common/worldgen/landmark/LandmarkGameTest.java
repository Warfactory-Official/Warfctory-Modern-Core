package com.norwood.wfcore.common.worldgen.landmark;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.block.GasVentBlock;
import com.norwood.wfcore.common.data.WFBlocks;

import java.util.List;
import java.util.function.Predicate;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class LandmarkGameTest {

    private static final int EDGE = LandmarkPlacer.REACH + 3;

    /** Hills with a lake in one corner, high above the arenas. */
    private static BlockPos hills(GameTestHelper helper, int lane) {
        ServerLevel level = helper.getLevel();
        BlockPos centre = new BlockPos(20_000 + lane * 96, 150, 20_000);
        for (int dx = -EDGE; dx <= EDGE; dx++) {
            for (int dz = -EDGE; dz <= EDGE; dz++) {
                int h = (int) Math.round(2 * Math.sin(dx / 11.0) + 2 * Math.cos(dz / 9.0));
                boolean lake = dx > 12 && dz > 12;
                for (int y = -8; y <= 24; y++) {
                    BlockState s = y > h && !(lake && y <= 0) ? Blocks.AIR.defaultBlockState() : lake && y > -4 && y <= 0 ? Blocks.WATER.defaultBlockState() :
                            y == h ? Blocks.GRASS_BLOCK.defaultBlockState() :
                                    y > h - 4 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState();
                    level.setBlock(centre.offset(dx, y, dz), s, 2);
                }
            }
        }
        return centre;
    }

    private static int count(ServerLevel level, BlockPos centre, Predicate<BlockState> what) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-EDGE, -8, -EDGE), centre.offset(EDGE, 16, EDGE))) {
            if (what.test(level.getBlockState(p))) {
                n++;
            }
        }
        return n;
    }

    private static BlockPos place(GameTestHelper helper, int lane, String target) {
        BlockPos centre = hills(helper, lane);
        ServerLevel level = helper.getLevel();
        int water = count(level, centre, s -> s.is(Blocks.WATER));
        SiteLandmark look = SiteLandmarks.of(level, target);
        helper.assertTrue(look != null, "no look for " + target);
        helper.assertTrue(new LandmarkPlacer(level, RandomSource.create(7 + lane), look, target, centre.getX(),
                centre.getZ()).place(), target + " refused");
        helper.assertTrue(count(level, centre, s -> s.is(Blocks.WATER)) == water, target + " touched the lake");
        return centre;
    }

    @GameTest(template = "powerline_arena_wide")
    public static void everyLookPlaces(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos uranium = place(helper, 0, "wf2:rich_uraninite_deposit");
        int ore = count(level, uranium, s -> s.getBlockHolder().getRegisteredName().equals("gtceu:tuff_uraninite_ore"));
        helper.assertTrue(ore > 3 && ore < 40, "uranium ore " + ore);
        helper.assertTrue(count(level, uranium, s -> s.is(Blocks.STRIPPED_OAK_LOG)) > 8, "no dead trees");
        BlockPos lithium = place(helper, 1, "wf2:lithium_deposit");
        helper.assertTrue(count(level, lithium, s -> s.is(Blocks.CALCITE)) > 100, "no pan");
        BlockPos oil = place(helper, 2, "gtceu:light_oil_deposit");
        int crude = count(level, oil, s -> !s.getFluidState().isEmpty() && !s.is(Blocks.WATER));
        helper.assertTrue(crude > 5 && crude < 200, "oil " + crude);
        BlockPos gas = place(helper, 3, "gtceu:natural_gas_deposit");
        helper.assertTrue(count(level, gas, s -> s.is(WFBlocks.GAS_VENT.get()) && s.getValue(GasVentBlock.LIT)) == 2,
                "burning vents");
        place(helper, 4, "wfcore:blue_topaz_deposit");
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(count(level, oil, s -> !s.getFluidState().isEmpty() && !s.is(Blocks.WATER)) == crude,
                    "oil ran out of its pool");
            helper.succeed();
        });
    }

    /** Block names resolve while placing => every target is placed once. */
    @GameTest(template = "powerline_arena_wide", timeoutTicks = 400)
    public static void everyTargetHasItsBlocks(GameTestHelper helper) {
        List<String> targets = helper.getLevel().registryAccess().registryOrThrow(SiteLandmark.KEY).stream()
                .flatMap(l -> l.targets().stream()).toList();
        helper.assertTrue(targets.size() == 22, "targets " + targets);
        targets.forEach(t -> place(helper, 6, t));
        helper.succeed();
    }
}
