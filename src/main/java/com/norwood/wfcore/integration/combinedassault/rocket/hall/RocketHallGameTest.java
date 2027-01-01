package com.norwood.wfcore.integration.combinedassault.rocket.hall;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.mui.MultiblockSchemaInfo;
import com.gregtechceu.gtceu.api.multiblock.error.BlockMatchingError;
import com.gregtechceu.gtceu.api.multiblock.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.multiblock.pattern.IBlockPattern;
import com.gregtechceu.gtceu.api.multiblock.pattern.PatternSlice;
import com.gregtechceu.gtceu.api.multiblock.pattern.PatternState;
import com.gregtechceu.gtceu.api.multiblock.util.AbstractStructureHelper;
import com.gregtechceu.gtceu.api.multiblock.util.BlockInfo;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMaterials;
import com.wf.wflib.testkit.api.ForcedChunks;
import it.unimi.dsi.fastutil.ints.Int2IntArrayMap;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.air;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.any;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class RocketHallGameTest {

    private static final Direction FRONT = Direction.WEST;
    private static final String MAIN = MultiblockControllerMachine.DEFAULT_STRUCTURE;

    @GameTest(template = "powerline_arena", batch = "rocket_hall_6", timeoutTicks = 2400)
    public static void theSoyuzHallFormsBreaksAndReforms(GameTestHelper helper) {
        cycle(helper, RocketHall.SOYUZ_BAYS, 4000);
    }

    @GameTest(template = "powerline_arena", batch = "rocket_hall_8", timeoutTicks = 2400)
    public static void theLargeHallFormsBreaksAndReforms(GameTestHelper helper) {
        cycle(helper, RocketHall.MOST_BAYS, 4600);
    }

    private static void cycle(GameTestHelper helper, int bays, int away) {
        Site site = new Site(helper, bays, away);
        ServerLevel level = site.level;
        helper.startSequence()
                .thenExecute(() -> ForcedChunks.set(level, site.chunks, true))
                .thenWaitUntil(ForcedChunks.ticking(level, site.chunks))
                .thenExecute(site::build)
                .thenWaitUntil(() -> helper.assertTrue(site.hall().isFormed(), "not formed: " + site.errors()))
                .thenExecute(() -> {
                    helper.assertTrue(site.hall().getParts().size() == 1, "parts " + site.hall().getParts().size());
                    site.log("cached cells " + site.hall().getDefaultPatternState().getCache().size());
                    IBlockPattern pattern = site.hall().getDefaultStructurePattern();
                    PatternState state = new PatternState();
                    state.setController(site.hall(), site.controller);
                    site.time("full check", 25, () -> helper.assertTrue(pattern.checkPatternAt(level, state, site.controller, FRONT, site.up(), false), "full check"));
                    site.time("cached check", 25, () -> site.hall().checkStructurePattern(MAIN));
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    int last = bays * RocketHall.BAY;
                    site.toggle("roof, end slice by controller", site.at(0, 15, 9), Blocks.AIR.defaultBlockState(), true);
                    site.toggle("column, middle", site.at(last / 2, 3, 0), Blocks.AIR.defaultBlockState(), true);
                    site.toggle("roof, far end", site.at(last, 15, 9), Blocks.AIR.defaultBlockState(), bays == RocketHall.SOYUZ_BAYS);
                    site.toggle("block in the crane path, middle", site.at(last / 2, 12, 9), Blocks.STONE.defaultBlockState(), true);
                    site.toggle("block on the floor inside", site.at(last / 2, 1, 9), Blocks.STONE.defaultBlockState(), false);
                    site.toggle("block beside the hall", site.at(last / 2, 1, -3), Blocks.STONE.defaultBlockState(), false);
                })
                .thenExecute(() -> {
                    level.setBlockAndUpdate(site.controller, Blocks.AIR.defaultBlockState());
                    ForcedChunks.set(level, site.chunks, false);
                })
                .thenSucceed();
    }

    @GameTest(template = "powerline_arena", batch = "rocket_hall_grow", timeoutTicks = 2400)
    public static void theSoyuzHallGrowsToTheLargeOne(GameTestHelper helper) {
        Site site = new Site(helper, RocketHall.MOST_BAYS, 6400);
        ServerLevel level = site.level;
        int soyuz = RocketHall.SOYUZ_BAYS * RocketHall.BAY + 1;
        int[] cells = new int[1];
        helper.startSequence()
                .thenExecute(() -> ForcedChunks.set(level, site.chunks, true))
                .thenWaitUntil(ForcedChunks.ticking(level, site.chunks))
                .thenExecute(() -> site.build(soyuz))
                .thenWaitUntil(() -> helper.assertTrue(site.hall().isFormed(), "not formed: " + site.errors()))
                .thenExecute(() -> {
                    cells[0] = site.cells();
                    helper.assertTrue(((RocketHallMachine) site.hall()).bays() == RocketHall.SOYUZ_BAYS, "bays at first");
                    // far end first: few placements hit the first gap, each of which rechecks the whole hall
                    for (int z = site.slices.length - 1; z >= soyuz; z--) {
                        for (int y = 0; y < RocketHall.HEIGHT; y++) {
                            for (int x = 0; x < RocketHall.WIDTH; x++) {
                                BlockState state = state(site.slices[z][y].charAt(x));
                                if (!state.isAir()) {
                                    level.setBlockAndUpdate(site.at(z, y, x), state);
                                }
                            }
                        }
                    }
                    helper.assertTrue(site.cells() > cells[0] + 2000, "not grown: " + cells[0] + " -> " + site.cells());
                    RocketHallMachine hall = (RocketHallMachine) site.hall();
                    helper.assertTrue(hall.bays() == RocketHall.MOST_BAYS, "bays " + hall.bays());
                    BlockPos roof = site.at(RocketHall.MOST_BAYS * RocketHall.BAY, 15, 9);
                    helper.assertTrue(roof.equals(hall.cell(RocketHall.MOST_BAYS * RocketHall.BAY, 15, 9)), "cells mirrored");
                    level.setBlockAndUpdate(roof, Blocks.AIR.defaultBlockState());
                    helper.assertTrue(hall.isFormed() && hall.bays() == RocketHall.MOST_BAYS - 1, "without the far end: bays " + hall.bays());
                    level.setBlockAndUpdate(site.controller, Blocks.AIR.defaultBlockState());
                    ForcedChunks.set(level, site.chunks, false);
                })
                .thenSucceed();
    }

    @GameTest(template = "powerline_arena", batch = "rocket_hall_unload", timeoutTicks = 12000)
    public static void theHallOutlivesChunkUnloads(GameTestHelper helper) {
        Site site = new Site(helper, RocketHall.SOYUZ_BAYS, 5200);
        ServerLevel level = site.level;
        ChunkPos home = new ChunkPos(site.controller);
        List<ChunkPos> near = List.of(home), far = List.of(new ChunkPos(site.at(RocketHall.SOYUZ_BAYS * RocketHall.BAY, 0, 9)));
        helper.startSequence()
                .thenExecute(() -> ForcedChunks.set(level, site.chunks, true))
                .thenWaitUntil(ForcedChunks.ticking(level, site.chunks))
                .thenExecute(site::build)
                .thenWaitUntil(() -> helper.assertTrue(site.hall().isFormed(), "not formed: " + site.errors()))
                .thenExecute(() -> {
                    ForcedChunks.set(level, site.chunks, false);
                    ForcedChunks.set(level, near, true);
                })
                .thenWaitUntil(() -> helper.assertTrue(!site.loaded(far.getFirst()), "far end still loaded"))
                .thenExecute(() -> {
                    helper.assertTrue(site.hall().isFormed(), "unformed by the far end unloading");
                    site.log("far end unloaded, controller loaded: formed, loaded chunks " + site.count() + "/" + site.chunks.size());
                    site.once("block broken by the controller with the far end unloaded", () -> level.setBlockAndUpdate(site.at(0, 15, 9), Blocks.AIR.defaultBlockState()));
                    site.once("and put back", () -> level.setBlockAndUpdate(site.at(0, 15, 9), roof()));
                    helper.assertTrue(site.hall().isFormed(), "not reformed: " + site.errors());
                    site.log("far end loaded by the check: " + site.loaded(far.getFirst()));
                })
                .thenWaitUntil(() -> helper.assertTrue(!site.loaded(far.getFirst()), "far end still loaded"))
                .thenExecute(() -> {
                    IBlockPattern pattern = site.hall().getDefaultStructurePattern();
                    PatternState state = new PatternState();
                    state.setController(site.hall(), site.controller);
                    site.once("full check loading " + (site.chunks.size() - site.count()) + " chunks from storage",
                            () -> helper.assertTrue(pattern.checkPatternAt(level, state, site.controller, FRONT, site.up(), false), "check"));
                    ForcedChunks.set(level, near, false);
                })
                .thenWaitUntil(() -> helper.assertTrue(site.count() == 0, "loaded " + site.count()))
                .thenExecute(() -> {
                    site.log("whole hall unloaded");
                    site.once("sync load of " + site.chunks.size() + " hall chunks from storage", () -> site.chunks.forEach(c -> level.getChunk(c.x, c.z)));
                    ForcedChunks.set(level, near, true);
                })
                .thenWaitUntil(() -> helper.assertTrue(site.loaded(home) && site.hall().isFormed() && site.hall().getDefaultPatternState().getState().isValid()
                        && site.hall().getParts().size() == 1, "not back: " + site.errors()))
                .thenExecute(() -> {
                    site.log("reloaded from the controller chunk alone: formed, parts 1, cached cells " + site.hall().getDefaultPatternState().getCache().size());
                    site.toggle("roof, far end after reload", site.at(RocketHall.SOYUZ_BAYS * RocketHall.BAY, 15, 9), Blocks.AIR.defaultBlockState(), true);
                    level.setBlockAndUpdate(site.controller, Blocks.AIR.defaultBlockState());
                    ForcedChunks.set(level, near, false);
                })
                .thenSucceed();
    }

    @GameTest(template = "powerline_arena", batch = "rocket_hall_variants", timeoutTicks = 2400)
    public static void theHallPatternVariantsAndAutoBuild(GameTestHelper helper) {
        Site site = new Site(helper, RocketHall.SOYUZ_BAYS, 5800);
        ServerLevel level = site.level;
        helper.startSequence()
                .thenExecute(() -> ForcedChunks.set(level, site.chunks, true))
                .thenWaitUntil(ForcedChunks.ticking(level, site.chunks))
                .thenExecute(() -> level.setBlockAndUpdate(site.controller, controllerState()))
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(!site.hall().isFormed(), "formed with nothing built");
                    BlockPattern pattern = (BlockPattern) site.hall().getDefaultStructurePattern();
                    Int2IntArrayMap repeats = new Int2IntArrayMap();
                    PatternSlice[] slices = pattern.getSlices();
                    for (int i = 0; i < slices.length; i++) {
                        repeats.put(i, slices[i].getMinRepeats());
                    }
                    Map<BlockPos, BlockInfo> preview = new HashMap<>();
                    AbstractStructureHelper.blockPattern(repeats).populate(new MultiblockSchemaInfo(RocketHall.HALL.get()), preview, pattern, null, FRONT, site.up(), false);
                    BlockPos origin = preview.entrySet().stream().filter(e -> e.getValue().getBlockState().is(RocketHall.HALL.getBlock())).findFirst().orElseThrow().getKey();
                    BlockPos shift = site.controller.subtract(origin);
                    int[] size = new int[3];
                    preview.keySet().forEach(p -> {
                        size[0] = Math.max(size[0], p.getX() + 1);
                        size[1] = Math.max(size[1], p.getY() + 1);
                        size[2] = Math.max(size[2], p.getZ() + 1);
                    });
                    site.log("preview: " + preview.size() + " blocks, size " + Arrays.toString(size));
                    site.once("terminal auto-build (setBlockAndUpdate per preview block, then check)", () -> {
                        preview.forEach((pos, info) -> level.setBlockAndUpdate(pos.offset(shift), info.getBlockState()));
                        site.hall().getDefaultPatternState().getCache().clear();
                        site.hall().checkAndFormStructure();
                    });
                    helper.assertTrue(site.hall().isFormed(), "auto-build did not form: " + site.errors());
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    site.variant(helper, "structure only", RocketHall.pattern(RocketHall.HALL.get(), any(), any()));
                    site.variant(helper, "crane path air", RocketHall.pattern(RocketHall.HALL.get(), air(), any()));
                    HallFooting.lay(level, HallFrame.of((RocketHallMachine) site.hall()), 0);
                    site.variant(helper, "all inside air", RocketHall.pattern(RocketHall.HALL.get(), air(), air()));
                    level.setBlockAndUpdate(site.controller, Blocks.AIR.defaultBlockState());
                    ForcedChunks.set(level, site.chunks, false);
                })
                .thenSucceed();
    }

    private static BlockState controllerState() {
        BlockState state = RocketHall.HALL.getBlock().defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, FRONT)
                : state.setValue(BlockStateProperties.HORIZONTAL_FACING, FRONT);
    }

    private static BlockState roof() {
        return ChemicalHelper.getBlock(TagPrefix.frameGt, WFMaterials.GalvanizedSteel).defaultBlockState();
    }

    private static BlockState state(char cell) {
        return switch (cell) {
            case RocketHall.FLOOR, RocketHall.APRON -> WFBlocks.CONCRETE_BASE.get().defaultBlockState();
            case RocketHall.COLUMN -> WFBlocks.REINFORCED_STAINLESS_CASING.get().defaultBlockState();
            case RocketHall.BEAM, RocketHall.PLINTH -> WFBlocks.GALVANIZED_STEEL_CASING.get().defaultBlockState();
            case RocketHall.WALL -> WFBlocks.ALUMINIUM_SHEET_CASING.get().defaultBlockState();
            case RocketHall.ROOF -> roof();
            case RocketHall.DECK -> GTBlocks.CASING_GRATE.getDefaultState();
            default -> Blocks.AIR.defaultBlockState();
        };
    }

    private static final class Site {

        final GameTestHelper helper;
        final ServerLevel level;
        final BlockPos controller;
        final int bays;
        final String[][] slices;
        final List<ChunkPos> chunks;

        Site(GameTestHelper helper, int bays, int away) {
            this.helper = helper;
            this.level = helper.getLevel();
            this.bays = bays;
            BlockPos from = helper.absolutePos(BlockPos.ZERO);
            controller = new BlockPos(from.getX() >> 4 << 4, from.getY() + 20, (from.getZ() + away >> 4 << 4) + 8);
            slices = RocketHall.slices(bays);
            Set<ChunkPos> set = new LinkedHashSet<>();
            for (int z = 0; z < slices.length; z++) {
                for (int x = 0; x < RocketHall.WIDTH; x++) {
                    set.add(new ChunkPos(at(z, 0, x)));
                }
            }
            chunks = new ArrayList<>(set);
        }

        Direction up() {
            return hall().getUpwardsFacing();
        }

        /** Slice from the controller's end, row from the floor, column from the open side; for {@link #FRONT}. */
        BlockPos at(int slice, int row, int column) {
            return controller.offset(slice, row - 1, RocketHall.WIDTH - 1 - column);
        }

        void build() {
            build(slices.length);
        }

        int cells() {
            return hall().getDefaultPatternState().getCache().size();
        }

        void build(int length) {
            for (int z = 0; z < length; z++) {
                for (int y = 0; y < RocketHall.HEIGHT; y++) {
                    for (int x = 0; x < RocketHall.WIDTH; x++) {
                        char cell = slices[z][y].charAt(x);
                        if (cell != RocketHall.CONTROLLER) {
                            level.setBlock(at(z, y, x), state(cell), 2);
                        }
                    }
                }
            }
            level.setBlockAndUpdate(at(0, 0, 9), GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock().defaultBlockState());
            level.setBlockAndUpdate(controller, controllerState());
        }

        MultiblockControllerMachine hall() {
            return (MultiblockControllerMachine) level.getBlockEntity(controller);
        }

        String errors() {
            return hall().getDefaultPatternState().getState() + " " + hall().getDefaultPatternState().getErrors().stream().limit(3)
                    .map(e -> e instanceof BlockMatchingError b ? e.pos() + " wants " + b.getBlocks() + " has " + level.getBlockState(e.pos()) : e.getClass().getSimpleName()).toList();
        }

        boolean loaded(ChunkPos chunk) {
            return level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null;
        }

        int count() {
            return (int) chunks.stream().filter(this::loaded).count();
        }

        void log(String line) {
            WFCore.LOGGER.info("HALL bays={} {}", bays, line);
        }

        void once(String what, Runnable action) {
            long start = System.nanoTime();
            action.run();
            log(String.format("%s: %.2f ms", what, (System.nanoTime() - start) / 1e6));
        }

        void time(String what, int runs, Runnable action) {
            double[] ms = new double[runs];
            for (int i = 0; i < runs; i++) {
                long start = System.nanoTime();
                action.run();
                ms[i] = (System.nanoTime() - start) / 1e6;
            }
            double first = ms[0];
            Arrays.sort(ms);
            log(String.format("%s: first %.2f median %.2f max %.2f ms, %d runs", what, first, ms[runs / 2], ms[runs - 1], runs));
        }

        /** Sets {@code other} and puts the old block back, timing each; the hall is formed before and after. */
        void toggle(String what, BlockPos pos, BlockState other, boolean unforms) {
            BlockState was = level.getBlockState(pos);
            int runs = 11;
            double[] set = new double[runs], restore = new double[runs];
            for (int i = 0; i < runs; i++) {
                long start = System.nanoTime();
                level.setBlockAndUpdate(pos, other);
                set[i] = (System.nanoTime() - start) / 1e6;
                helper.assertTrue(hall().isFormed() != unforms, what + ": formed " + hall().isFormed());
                start = System.nanoTime();
                level.setBlockAndUpdate(pos, was);
                restore[i] = (System.nanoTime() - start) / 1e6;
                helper.assertTrue(hall().isFormed(), what + ": not reformed, " + errors());
            }
            Arrays.sort(set);
            Arrays.sort(restore);
            log(String.format("%s: change median %.2f max %.2f ms, restore median %.2f max %.2f ms, %s", what,
                    set[runs / 2], set[runs - 1], restore[runs / 2], restore[runs - 1], unforms ? "unforms and reforms" : "stays formed"));
        }

        void variant(GameTestHelper test, String name, IBlockPattern pattern) {
            PatternState state = new PatternState();
            state.setController(hall(), controller);
            time("variant " + name + " full check", 40, () -> test.assertTrue(pattern.checkPatternAt(level, state, controller, FRONT, up(), false), name));
            log("variant " + name + " cached cells " + state.getCache().size());
            time("variant " + name + " cached check", 40, () -> pattern.checkPatternFastAt(level, state, controller, FRONT, up(), false));
        }
    }
}
