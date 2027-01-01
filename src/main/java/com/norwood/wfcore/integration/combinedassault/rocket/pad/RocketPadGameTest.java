package com.norwood.wfcore.integration.combinedassault.rocket.pad;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.multiblock.error.BlockMatchingError;
import com.gregtechceu.gtceu.api.multiblock.pattern.IBlockPattern;
import com.gregtechceu.gtceu.api.multiblock.pattern.PatternState;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMaterials;
import com.wf.combinedassault.CombinedAssault;
import com.wf.combinedassault.pack.CommonAssetsManager;
import com.wf.combinedassault.rail.RailContent;
import com.wf.combinedassault.rail.RailLevel;
import com.wf.combinedassault.rail.TrackItem;
import com.wf.combinedassault.rail.car.RailCar;
import com.wf.combinedassault.rocket.RocketVehicle;
import com.wf.combinedassault.rocket.ground.PadContent;
import com.wf.wflib.testkit.api.ForcedChunks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class RocketPadGameTest {

    private static final String TEMPLATE = "powerline_arena";

    @GameTest(template = TEMPLATE, batch = "rocket_pad_facings", timeoutTicks = 2400)
    public static void thePadFormsInEveryFacing(GameTestHelper helper) {
        // base() from the controller, per facing
        Map<Direction, BlockPos> bases = Map.of(Direction.WEST, new BlockPos(12, -3, -12), Direction.NORTH, new BlockPos(12, -3, 12),
                Direction.EAST, new BlockPos(-12, -3, 12), Direction.SOUTH, new BlockPos(-12, -3, -12));
        List<Site> sites = new ArrayList<>();
        int away = 7000;
        for (Direction front : Direction.Plane.HORIZONTAL) {
            sites.add(new Site(helper, away, front));
            away += 160;
        }
        ServerLevel level = helper.getLevel();
        helper.startSequence()
                .thenExecute(() -> sites.forEach(Site::force))
                .thenWaitUntil(() -> sites.forEach(site -> ForcedChunks.ticking(level, site.chunks).run()))
                .thenExecute(() -> sites.forEach(Site::buildPad))
                .thenWaitUntil(() -> sites.forEach(site -> helper.assertTrue(site.pad().isFormed(), site.front + " " + site.errors(site.pad()))))
                .thenExecute(() -> {
                    for (Site site : sites) {
                        RocketPadMachine pad = site.pad();
                        helper.assertTrue(pad.getParts().size() == 3, "parts " + pad.getParts().size());
                        Vec3 want = Vec3.atBottomCenterOf(site.controller.offset(bases.get(site.front)));
                        helper.assertTrue(pad.base().equals(want), site.front + " base " + pad.base() + " not " + want);
                        helper.assertTrue(level.getBlockState(BlockPos.containing(pad.base())).isAir(), "base in a block");
                        site.layRail();
                        helper.assertTrue(pad.isFormed(), site.front + " rail breaks the pad: " + site.errors(pad));
                    }
                    Site site = sites.getFirst();
                    RocketPadMachine pad = site.pad();
                    IBlockPattern pattern = pad.getDefaultStructurePattern();
                    PatternState state = new PatternState();
                    state.setController(pad, site.controller);
                    site.log("cached cells " + pad.getDefaultPatternState().getCache().size());
                    time(site, "full check", 25, () -> helper.assertTrue(
                            pattern.checkPatternAt(level, state, site.controller, site.front, pad.getUpwardsFacing(), false), "full check"));
                    time(site, "cached check", 25, () -> pad.checkStructurePattern(MultiblockControllerMachine.DEFAULT_STRUCTURE));
                    sites.forEach(Site::clear);
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = "rocket_pad_fuel", timeoutTicks = 2400)
    public static void aRocketIsHeldFuelledFromTheHatchesAndLetGo(GameTestHelper helper) {
        Site site = new Site(helper, 8000, Direction.SOUTH);
        ServerLevel level = site.level;
        Fluid kerosene = fluid("wflib:kerosene"), oxygen = fluid("gtceu:liquid_oxygen");
        double[] fuel = new double[1];
        int[] tanks = new int[2];
        helper.startSequence()
                .thenExecute(site::force)
                .thenWaitUntil(ForcedChunks.ticking(level, site.chunks))
                .thenExecute(site::buildPad)
                .thenWaitUntil(() -> helper.assertTrue(site.pad().isFormed(), "not formed: " + site.errors(site.pad())))
                .thenExecute(() -> {
                    helper.assertTrue(new FluidStack(kerosene, 1).is(PadContent.KEROSENE) && new FluidStack(oxygen, 1).is(PadContent.OXIDIZER),
                            "fluids not tagged");
                    site.stand();
                    site.rocket.empty();
                })
                .thenWaitUntil(site::awaitClamp)
                .thenExecute(() -> {
                    site.hatch("fluid_hatch_kerosene").tank.setFluidInTank(0, new FluidStack(kerosene, 8000));
                    site.hatch("fluid_hatch_liquid_oxygen").tank.setFluidInTank(0, new FluidStack(oxygen, 8000));
                    fuel[0] = site.rocket.fuel();
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    tanks[0] = site.amount("fluid_hatch_kerosene", kerosene);
                    tanks[1] = site.amount("fluid_hatch_liquid_oxygen", oxygen);
                    double given = 16_000 - tanks[0] - tanks[1], got = site.rocket.fuel() - fuel[0];
                    helper.assertTrue(given >= 19 * 200 && Math.abs(got - given) < 1, "hatches gave " + given + ", rocket took " + got);
                    // whole mB a tick: 56 of 200 for 5 : 13
                    helper.assertTrue(Math.abs((8000 - tanks[0]) / given - 56.0 / 200) < 1e-6, "kerosene share " + (8000 - tanks[0]) / given);
                    helper.assertTrue(site.pad().pad().arms(1) > 0.3F, "arms " + site.pad().pad().arms(1));
                    fuel[0] = site.rocket.fuel();
                    site.pad().pad().drain(true);
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    int back = site.amount("fluid_hatch_kerosene", kerosene) - tanks[0] + site.amount("fluid_hatch_liquid_oxygen", oxygen) - tanks[1];
                    helper.assertTrue(back >= 9 * 200 && Math.abs(fuel[0] - site.rocket.fuel() - back) < 1,
                            "hatches got " + back + ", rocket gave " + (fuel[0] - site.rocket.fuel()));
                    site.pad().pad().drain(false);
                    site.rocket.stages().forEach(part -> part.load(part.room()));
                    site.rocket.stage();
                })
                .thenWaitUntil(() -> helper.assertTrue(!site.rocket.clampedByPad() && site.pad().pad().held() == null
                        && site.rocket.getY() > site.pad().base().y + 20, "on the pad at " + site.rocket.getY()))
                .thenExecute(() -> {
                    helper.assertTrue(!site.rocket.isDestroyed(), "destroyed");
                    site.clear();
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = "rocket_pad_break", timeoutTicks = 2400)
    public static void aBrokenPadDropsItsRocket(GameTestHelper helper) {
        Site site = new Site(helper, 8400, Direction.EAST);
        ServerLevel level = site.level;
        BlockState[] was = new BlockState[1];
        BlockPos[] casing = new BlockPos[1];
        helper.startSequence()
                .thenExecute(site::force)
                .thenWaitUntil(ForcedChunks.ticking(level, site.chunks))
                .thenExecute(site::buildPad)
                .thenWaitUntil(() -> helper.assertTrue(site.pad().isFormed(), "not formed: " + site.errors(site.pad())))
                .thenExecute(site::stand)
                .thenWaitUntil(site::awaitClamp)
                .thenExecute(() -> {
                    casing[0] = site.pad().world(PadLayout.PAD.cells("casing").getFirst());
                    was[0] = level.getBlockState(casing[0]);
                    level.setBlockAndUpdate(casing[0], Blocks.AIR.defaultBlockState());
                    helper.assertTrue(!site.pad().isFormed() && site.pad().pad().held() == null && !site.rocket.clampedByPad(), "still held");
                })
                .thenExecuteFor(25, () -> {
                    helper.assertTrue(!site.rocket.clampedByPad(), "taken by a broken pad");
                    // in reach of the pad the whole time
                    site.rocket.setPos(site.pad().base());
                    site.rocket.setDeltaMovement(Vec3.ZERO);
                })
                .thenExecute(() -> level.setBlockAndUpdate(casing[0], was[0]))
                .thenWaitUntil(site::awaitClamp)
                .thenExecute(() -> {
                    level.setBlockAndUpdate(site.controller, Blocks.AIR.defaultBlockState());
                    helper.assertTrue(!site.rocket.clampedByPad(), "held by no controller");
                    site.clear();
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = "rocket_pad_unload", timeoutTicks = 4000)
    public static void aHeldRocketOutlastsItsPadUnloading(GameTestHelper helper) {
        Site site = new Site(helper, 10400, Direction.WEST);
        ServerLevel level = site.level;
        helper.startSequence()
                .thenExecute(site::force)
                .thenWaitUntil(ForcedChunks.ticking(level, site.chunks))
                .thenExecute(() -> {
                    site.buildPad();
                    site.buildTower();
                })
                .thenWaitUntil(() -> helper.assertTrue(site.pad().isFormed() && site.tower().isFormed(),
                        "not formed: " + site.errors(site.pad()) + site.errors(site.tower())))
                .thenExecute(site::stand)
                .thenWaitUntil(site::awaitClamp)
                .thenWaitUntil(() -> helper.assertTrue(site.tower().walkSolid(), "tower not deployed"))
                .thenExecute(() -> ForcedChunks.set(level, site.chunks, false))
                .thenWaitUntil(() -> helper.assertTrue(site.rocket.isRemoved() && !level.isLoaded(site.controller), "still loaded"))
                .thenExecute(site::force)
                .thenWaitUntil(ForcedChunks.ticking(level, site.chunks))
                .thenWaitUntil(() -> helper.assertTrue(level.getEntity(site.rocket.getUUID()) instanceof RocketVehicle, "rocket not back"))
                .thenExecute(() -> site.rocket = (RocketVehicle) level.getEntity(site.rocket.getUUID()))
                .thenExecuteFor(300, () -> {
                    helper.assertTrue(site.rocket.clampedByPad() && site.rocket.getUUID().equals(site.pad().pad().held()),
                            "let go at " + site.rocket.position().subtract(site.pad().base()) + ", pad holds " + site.pad().pad().held());
                    helper.assertTrue(site.rocket.position().distanceTo(site.pad().base()) < 0.05, "moved to " + site.rocket.position());
                    helper.assertTrue(site.tower().deployed(), "tower parked");
                })
                .thenExecute(() -> {
                    helper.assertTrue(site.pad().isFormed() && site.pad().getParts().size() == 3, "parts " + site.pad().getParts().size());
                    helper.assertTrue(site.rocket.stages().size() == 7, "stages " + site.rocket.stages().size());
                    site.walk(helper, true);
                    site.clear();
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = "rocket_pad_wreck", timeoutTicks = 2400)
    public static void aWreckedPadKeepsItsFoundations(GameTestHelper helper) {
        Site site = new Site(helper, 8800, Direction.NORTH);
        ServerLevel level = site.level;
        Map<BlockPos, Block> stay = new HashMap<>(), go = new HashMap<>();
        BlockPos[] control = new BlockPos[1];
        helper.startSequence()
                .thenExecute(site::force)
                .thenWaitUntil(ForcedChunks.ticking(level, site.chunks))
                .thenExecute(() -> {
                    site.buildPad();
                    site.buildTower();
                })
                .thenWaitUntil(() -> helper.assertTrue(site.pad().isFormed() && site.tower().isFormed(),
                        "not formed: " + site.errors(site.pad()) + site.errors(site.tower())))
                .thenExecute(site::stand)
                .thenWaitUntil(site::awaitClamp)
                .thenWaitUntil(() -> helper.assertTrue(site.tower().walkSolid(), "tower not deployed"))
                .thenExecute(() -> {
                    RocketPadMachine pad = site.pad();
                    site.layRail();
                    for (BlockPos cell : PadLayout.PAD.cells("controller", "concrete", "pillar", "deflector_casing")) {
                        stay.put(pad.world(cell), level.getBlockState(pad.world(cell)).getBlock());
                    }
                    for (BlockPos at : site.tower().stay()) {
                        stay.put(at, level.getBlockState(at).getBlock());
                    }
                    for (BlockPos cell : PadLayout.PAD.cells("casing", "masked", "fence", "track_bed", "energy_hatch",
                            "fluid_hatch_kerosene", "fluid_hatch_liquid_oxygen")) {
                        go.put(pad.world(cell), level.getBlockState(pad.world(cell)).getBlock());
                    }
                    for (BlockPos cell : PadLayout.TOWER.cells("frame", "fence", "tower_floor", "energy_hatch")) {
                        BlockPos at = site.tower().world(cell);
                        if (!stay.containsKey(at)) {
                            go.put(at, level.getBlockState(at).getBlock());
                        }
                    }
                    site.rocket.setDestroyed();
                    // a foundation casing outside the structure, as far from the blast as the nearest of its own
                    control[0] = BlockPos.containing(pad.base()).offset(0, 1, 3);
                    level.setBlockAndUpdate(control[0], WFBlocks.REINFORCED_STAINLESS_CASING.get().defaultBlockState());
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(!level.getBlockState(control[0]).is(WFBlocks.REINFORCED_STAINLESS_CASING.get()), "no blast");
                    long lost = stay.entrySet().stream().filter(e -> !level.getBlockState(e.getKey()).is(e.getValue())).count();
                    helper.assertTrue(lost == 0, lost + " of " + stay.size() + " staying blocks lost");
                    long left = go.entrySet().stream().filter(e -> level.getBlockState(e.getKey()).is(e.getValue())).count();
                    helper.assertTrue(left == 0, left + " of " + go.size() + " going blocks left");
                    helper.assertTrue(WalkCell.ALL.stream().noneMatch(cell -> level.getBlockState(site.tower().world(cell.cell())).is(RocketPad.WALKWAY.get())),
                            "walkway left");
                    site.log("wreck: " + stay.size() + " stay, " + go.size() + " go");
                    site.clear();
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = "rocket_pad_tower", timeoutTicks = 2400)
    public static void theTowerServesAHeldRocketAndKeepsOutOfTheWay(GameTestHelper helper) {
        Site site = new Site(helper, 9200, Direction.SOUTH);
        ServerLevel level = site.level;
        RailCar[] car = new RailCar[1];
        ArmorStand[] rider = new ArmorStand[1];
        WalkCell floor = WalkCell.ALL.stream().filter(cell -> cell.floor() && cell.cell().getY() == 27).findFirst().orElseThrow();
        helper.startSequence()
                .thenExecute(site::force)
                .thenWaitUntil(ForcedChunks.ticking(level, site.chunks))
                .thenExecute(() -> {
                    site.buildPad();
                    site.buildTower();
                })
                .thenWaitUntil(() -> helper.assertTrue(site.pad().isFormed() && site.tower().isFormed(),
                        "not formed: " + site.errors(site.pad()) + site.errors(site.tower())))
                .thenIdle(25)
                .thenExecute(() -> {
                    helper.assertTrue(!site.tower().deployed(), "deployed with no rocket");
                    site.walk(helper, false);
                    site.stand();
                })
                .thenWaitUntil(site::awaitClamp)
                .thenWaitUntil(() -> helper.assertTrue(site.tower().travel(1) == 1, "not deployed " + site.tower().travel(1)))
                .thenExecute(() -> {
                    site.walk(helper, true);
                    helper.assertTrue(site.tower().isFormed() && site.pad().isFormed(), "unformed by the walkway");
                    BlockPos at = site.tower().world(floor.cell());
                    rider[0] = Objects.requireNonNull(EntityType.ARMOR_STAND.create(level));
                    rider[0].moveTo(at.getX() + 0.5, at.getY() + 1.5, at.getZ() + 0.5);
                    level.addFreshEntity(rider[0]);
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    double top = site.tower().world(floor.cell()).getY() + 1;
                    helper.assertTrue(Math.abs(rider[0].getY() - top) < 0.01, "rider not on the platform " + (rider[0].getY() - top));
                    car[0] = site.erector(-40);
                })
                .thenWaitUntil(() -> helper.assertTrue(!site.tower().deployed(), "deployed with an erector near"))
                .thenExecute(() -> {
                    site.walk(helper, false);
                    Vec3 landing = Vec3.atBottomCenterOf(site.tower().world(new BlockPos(3, 28, -8)));
                    helper.assertTrue(rider[0].position().distanceTo(landing) < 0.1, "rider at " + rider[0].position() + " not " + landing);
                })
                .thenIdle(RocketTowerMachine.TRAVEL + 20)
                .thenExecute(() -> {
                    helper.assertTrue(site.tower().travel(1) == 0 && !site.tower().deployed(), "not parked");
                    Vec3 landing = Vec3.atBottomCenterOf(site.tower().world(new BlockPos(3, 28, -8)));
                    helper.assertTrue(rider[0].position().distanceTo(landing) < 0.1, "rider fell to " + rider[0].position());
                    car[0].discard();
                })
                .thenWaitUntil(() -> helper.assertTrue(site.tower().travel(1) == 1, "not deployed again"))
                .thenExecute(() -> site.rocket.stage())
                .thenWaitUntil(() -> helper.assertTrue(!site.tower().deployed(), "deployed with engines lit"))
                .thenExecute(() -> {
                    rider[0].discard();
                    site.clear();
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = "rocket_pad_mast", timeoutTicks = 2400)
    public static void theLightningMastFormsInEveryFacing(GameTestHelper helper) {
        List<Site> sites = new ArrayList<>();
        int away = 9600;
        for (Direction front : Direction.Plane.HORIZONTAL) {
            sites.add(new Site(helper, away, front));
            away += 40;
        }
        ServerLevel level = helper.getLevel();
        helper.startSequence()
                .thenExecute(() -> sites.forEach(Site::force))
                .thenWaitUntil(() -> sites.forEach(site -> ForcedChunks.ticking(level, site.chunks).run()))
                .thenExecute(() -> sites.forEach(site -> site.build(PadLayout.MAST, site.controller, RocketPad.MAST.getBlock())))
                .thenWaitUntil(() -> sites.forEach(site -> {
                    MultiblockControllerMachine mast = (MultiblockControllerMachine) level.getBlockEntity(site.controller);
                    helper.assertTrue(mast.isFormed(), site.front + " " + site.errors(mast));
                }))
                .thenExecute(() -> sites.forEach(Site::clear))
                .thenSucceed();
    }

    private static Fluid fluid(String id) {
        return BuiltInRegistries.FLUID.get(ResourceLocation.parse(id));
    }

    private static void time(Site site, String what, int runs, Runnable action) {
        double[] ms = new double[runs];
        for (int i = 0; i < runs; i++) {
            long start = System.nanoTime();
            action.run();
            ms[i] = (System.nanoTime() - start) / 1e6;
        }
        double first = ms[0];
        Arrays.sort(ms);
        site.log(String.format("%s: first %.2f median %.2f max %.2f ms, %d runs", what, first, ms[runs / 2], ms[runs - 1], runs));
    }

    private static final class Site {

        final GameTestHelper helper;
        final ServerLevel level;
        /** The pad's, or the mast's. */
        final BlockPos controller;
        final Direction front;
        final List<ChunkPos> chunks;
        RocketVehicle rocket;

        Site(GameTestHelper helper, int away, Direction front) {
            this.helper = helper;
            this.level = helper.getLevel();
            this.front = front;
            BlockPos from = helper.absolutePos(BlockPos.ZERO);
            controller = new BlockPos((from.getX() >> 4 << 4) + 8, from.getY() + 20, (from.getZ() + away >> 4 << 4) + 8);
            Set<ChunkPos> set = new LinkedHashSet<>();
            for (int x = -48; x <= 48; x += 16) {
                for (int z = -48; z <= 48; z += 16) {
                    set.add(new ChunkPos(controller.offset(x, 0, z)));
                }
            }
            chunks = new ArrayList<>(set);
        }

        void force() {
            ForcedChunks.set(level, chunks, true);
        }

        void buildPad() {
            build(PadLayout.PAD, controller, RocketPad.PAD.getBlock());
        }

        void buildTower() {
            BlockPos at = PadLayout.PAD.world(controller, front, PadLayout.TOWER.controller);
            build(PadLayout.TOWER, at, RocketPad.TOWER.getBlock());
        }

        RocketPadMachine pad() {
            return (RocketPadMachine) level.getBlockEntity(controller);
        }

        RocketTowerMachine tower() {
            return (RocketTowerMachine) level.getBlockEntity(PadLayout.PAD.world(controller, front, PadLayout.TOWER.controller));
        }

        /** Every cell of the layout, air cells included; the controller last. */
        void build(PadLayout layout, BlockPos at, Block machine) {
            for (int y = 0; y < layout.size.getY(); y++) {
                for (int z = 0; z < layout.size.getZ(); z++) {
                    for (int x = 0; x < layout.size.getX(); x++) {
                        BlockPos cell = layout.min.offset(x, y, z);
                        char role = layout.at(cell.getX(), cell.getY(), cell.getZ());
                        if (role != PadLayout.ANY && !cell.equals(layout.controller)) {
                            level.setBlock(layout.world(at, front, cell), state(layout, role).rotate(PadLayout.turn(front)), Block.UPDATE_CLIENTS);
                        }
                    }
                }
            }
            BlockState state = machine.defaultBlockState();
            level.setBlockAndUpdate(at, state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, front)
                    : state.setValue(BlockStateProperties.HORIZONTAL_FACING, front));
        }

        private static BlockState state(PadLayout layout, char role) {
            if (role == PadLayout.AIR || role == PadLayout.WALK || role == PadLayout.PAD.role("track_bed") && layout == PadLayout.PAD) {
                return Blocks.AIR.defaultBlockState();
            }
            String name = layout.json().getAsJsonObject("key").get(String.valueOf(role)).getAsString();
            return switch (name) {
                case "concrete" -> WFBlocks.CONCRETE_BASE.get().defaultBlockState();
                case "casing", "masked" -> WFBlocks.GALVANIZED_STEEL_CASING.get().defaultBlockState();
                case "pillar", "deflector_casing" -> WFBlocks.REINFORCED_STAINLESS_CASING.get().defaultBlockState();
                case "fence" -> Blocks.IRON_BARS.defaultBlockState();
                case "energy_hatch" -> GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock().defaultBlockState();
                case "fluid_hatch_kerosene", "fluid_hatch_liquid_oxygen" -> GTMachines.FLUID_IMPORT_HATCH[GTValues.LV].getBlock().defaultBlockState();
                case "frame" -> ChemicalHelper.getBlock(TagPrefix.frameGt, WFMaterials.GalvanizedSteel).defaultBlockState();
                case "tower_floor" -> GTBlocks.CASING_GRATE.getDefaultState();
                default -> RocketPad.STAIR.defaultBlockState().setValue(StairBlock.FACING,
                        Objects.requireNonNull(Direction.byName(name.substring("stair_ascending_".length()))));
            };
        }

        void stand() {
            rocket = RocketVehicle.assemble(level, CombinedAssault.modLocation("soyuz_core"), pad().base(), 0);
        }

        /** As by hand, from outside to the last cell the pad keeps for it. */
        void layRail() {
            Vec3 from = Vec3.atBottomCenterOf(PadLayout.PAD.world(controller, front, new BlockPos(-44, 0, 0)));
            Vec3 to = Vec3.atBottomCenterOf(PadLayout.PAD.world(controller, front, new BlockPos(-5, 0, 0)));
            RailLevel rail = RailLevel.get(level);
            double heading = Math.atan2(to.z - from.z, to.x - from.x);
            TrackItem.Click start = TrackItem.click(rail, null, from, heading, 1000);
            TrackItem.Click laid = TrackItem.click(rail, start.next(), to, heading, 1000);
            helper.assertTrue(laid.cost() > 0, front + " " + laid.message().getString());
            for (BlockPos cell : PadLayout.PAD.cells("track_bed")) {
                helper.assertTrue(level.getBlockState(pad().world(cell)).is(RailContent.TRACK.get()), front + " no track at " + cell);
            }
        }

        /** The layout has nothing under the nozzles: holds the rocket up until the pad's next look. */
        void awaitClamp() {
            if (!rocket.clampedByPad()) {
                rocket.setPos(pad().base());
                rocket.setDeltaMovement(Vec3.ZERO);
            }
            helper.assertTrue(rocket.clampedByPad() && rocket.getUUID().equals(pad().pad().held()), "not held, at "
                    + rocket.position().subtract(pad().base()) + ", tilt " + rocket.tilt());
        }

        FluidHatchPartMachine hatch(String role) {
            return (FluidHatchPartMachine) level.getBlockEntity(pad().world(PadLayout.PAD.cells(role).getFirst()));
        }

        int amount(String role, Fluid fluid) {
            FluidStack in = hatch(role).tank.getFluidInTank(0);
            helper.assertTrue(in.isEmpty() || in.is(fluid), role + " holds " + in.getHoverName().getString());
            return in.getAmount();
        }

        /** Every walkway cell stands, solid as told. */
        void walk(GameTestHelper test, boolean solid) {
            for (WalkCell cell : WalkCell.ALL) {
                BlockPos at = tower().world(cell.cell());
                BlockState state = level.getBlockState(at);
                test.assertTrue(state.is(RocketPad.WALKWAY.get()), "no walkway at " + cell.cell());
                test.assertTrue(state.getCollisionShape(level, at).isEmpty() != solid, "walkway at " + cell.cell() + " solid " + !solid);
            }
        }

        /** An erector car {@code x} along the pad layout from the axis, on footing. */
        RailCar erector(int x) {
            BlockPos at = PadLayout.PAD.world(controller, front, new BlockPos(x, 0, 0));
            for (int dx = -16; dx <= 16; dx++) {
                for (int dz = -16; dz <= 16; dz++) {
                    level.setBlock(at.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
            RailCar car = (RailCar) CommonAssetsManager.vehicleDataManager().getVehicleData(CombinedAssault.modLocation("rail_rocket_erector"))
                    .orElseThrow().construct(level, Vec3.atBottomCenterOf(at), 0, 0);
            level.addFreshEntity(car);
            return car;
        }

        String errors(MultiblockControllerMachine machine) {
            return machine.getDefaultPatternState().getState() + " " + machine.getDefaultPatternState().getErrors().stream().limit(3)
                    .map(e -> e instanceof BlockMatchingError b ? e.pos() + " wants " + b.getBlocks() + " has " + level.getBlockState(e.pos())
                            : e.getClass().getSimpleName()).toList();
        }

        void log(String line) {
            WFCore.LOGGER.info("PAD {} {}", front, line);
        }

        void clear() {
            if (rocket != null) {
                rocket.stages().stream().map(RocketVehicle::payload).filter(Objects::nonNull).distinct().toList()
                        .forEach(entity -> entity.discard());
                rocket.stages().forEach(RocketVehicle::discard);
            }
            level.setBlockAndUpdate(controller, Blocks.AIR.defaultBlockState());
            ForcedChunks.set(level, chunks, false);
        }
    }
}
