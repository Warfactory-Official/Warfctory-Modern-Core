package com.norwood.wfcore.integration.combinedassault.rocket.hall;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMaterials;
import com.wf.combinedassault.rail.RailLevel;
import com.wf.combinedassault.rail.car.RailCar;
import com.wf.combinedassault.rail.gametest.TrainGameTest;
import com.wf.combinedassault.rocket.RocketVehicle;
import com.wf.combinedassault.vehicle.entity.AbstractVehicle;
import com.wf.wflib.testkit.api.ForcedChunks;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class RocketBuildGameTest {

    private static final Direction FRONT = Direction.NORTH;
    private static final String TEMPLATE = "powerline_arena";
    private static final int CORE_LIFTED = 5;

    @GameTest(template = TEMPLATE, batch = "rocket_build_whole", timeoutTicks = 12000)
    public static void theCranesBuildACrewedSoyuzOntoTheTransporter(GameTestHelper helper) {
        Site site = new Site(helper, 12000);
        Map<UUID, Vec3> seen = new LinkedHashMap<>();
        double[] worst = new double[1];
        double[] mass = new double[2];
        site.ready(helper)
                .thenExecute(() -> {
                    mass[0] = site.consistMass();
                    helper.assertTrue(site.machine().start().getString().equals(said("started")), "not started: " + site.machine().start().getString());
                })
                .thenWaitUntil(() -> {
                    site.power();
                    for (RocketVehicle part : site.rockets()) {
                        Vec3 was = seen.put(part.getUUID(), part.position());
                        if (was != null) {
                            worst[0] = Math.max(worst[0], was.distanceTo(part.position()));
                        }
                    }
                    helper.assertTrue(!site.machine().build().busy(), "building " + site.machine().build().group() + " " + site.machine().build().step());
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(worst[0] < 0.4, "a part jumped " + worst[0]);
                    for (String slot : HallProgram.BUILD.order) {
                        helper.assertTrue(HallBuild.occupant(site.car, slot) != null, "not joined: " + slot);
                        helper.assertTrue(site.machine().build().part(slot) == null, "still on a stand: " + slot);
                    }
                    RocketVehicle core = (RocketVehicle) HallBuild.occupant(site.car, "core");
                    List<RocketVehicle> stages = core.stages();
                    helper.assertTrue(stages.size() == 9, "stages " + stages.size());
                    helper.assertTrue(site.rockets().size() == 9, "vehicles " + site.rockets().size());
                    helper.assertTrue(stages.stream().noneMatch(RocketVehicle::held), "still held");
                    double parts = stages.stream().mapToDouble(AbstractVehicle::unladenMass).sum();
                    mass[1] = site.consistMass();
                    helper.assertTrue(Math.abs(mass[1] - mass[0] - parts) < 0.01 * parts, "mass " + mass[0] + " + " + parts + " != " + mass[1]);
                    helper.assertTrue(site.car.isRailed() && site.car.erector().jaws() == 0, "car railed " + site.car.isRailed() + " jaws " + site.car.erector().jaws());
                    WFCore.LOGGER.info("HALL built: rocket {} kg, consist {} kg, largest step of a part {} blocks", parts, mass[1], worst[0]);
                })
                .thenExecute(() -> seen.put(site.car.getUUID(), site.car.position()))
                .thenExecuteFor(60, () -> RailLevel.get(site.level).trains().of(site.car.getUUID()).consist().push(8))
                .thenExecute(() -> {
                    double gone = site.car.position().distanceTo(seen.get(site.car.getUUID()));
                    AbstractVehicle core = HallBuild.occupant(site.car, "core");
                    helper.assertTrue(gone > 10 && core != null && Math.abs(core.getZ() - site.car.getZ() - 21) < 1.5,
                            "driven " + gone + ", core " + (core == null ? "lost" : core.getZ() - site.car.getZ()));
                    site.end();
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = "rocket_build_reload", timeoutTicks = 12000)
    public static void theBuildOutlivesAChunkUnloadMidLift(GameTestHelper helper) {
        Site site = new Site(helper, 12400);
        int[] step = new int[1];
        site.lifting(helper)
                .thenExecute(() -> {
                    step[0] = site.machine().build().step();
                    ForcedChunks.set(site.level, site.chunks, false);
                })
                .thenWaitUntil(() -> helper.assertTrue(site.loaded() == 0, "loaded " + site.loaded()))
                .thenIdle(40)
                .thenExecute(() -> ForcedChunks.set(site.level, site.chunks, true))
                .thenWaitUntil(() -> {
                    site.power();
                    helper.assertTrue(site.machine() != null && joined(site, "core"), "core not joined after reload");
                })
                .thenExecute(() -> {
                    helper.assertTrue(site.machine().build().busy(), "build forgotten");
                    helper.assertTrue(site.rockets().size() == 9, "vehicles " + site.rockets().size());
                    helper.assertTrue(site.machine().build().part("third") != null && site.rocket(site.machine().build().part("third")).held(), "third let go");
                    site.end();
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = "rocket_build_broken", timeoutTicks = 6000)
    public static void aHallBrokenMidLiftDropsItsLoad(GameTestHelper helper) {
        Site site = new Site(helper, 12800);
        Vec3[] load = new Vec3[1];
        UUID[] core = new UUID[1];
        site.lifting(helper)
                .thenExecute(() -> {
                    core[0] = site.machine().build().part("core");
                    load[0] = site.rocket(core[0]).position();
                    helper.assertTrue(site.level.getBlockState(site.at(30, 5, 16)).is(RocketHall.FOOTING.get())
                            && !site.level.getBlockState(site.at(30, 5, 16)).getCollisionShape(site.level, site.at(30, 5, 16)).isEmpty(), "no rail footing");
                    helper.assertTrue(site.level.getBlockState(site.at(20, 1, 15)).is(RocketHall.FOOTING.get()), "no stair footing");
                    site.level.setBlockAndUpdate(site.at(30, 15, 9), Blocks.AIR.defaultBlockState());
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertTrue(!site.machine().build().busy(), "still building");
                    helper.assertTrue(site.rockets().size() == 9, "vehicles " + site.rockets().size());
                    helper.assertTrue(site.rockets().stream().noneMatch(RocketVehicle::held), "still held");
                    helper.assertTrue(site.rocket(core[0]).getY() < load[0].y - 0.5, "load did not drop: " + load[0].y + " -> " + site.rocket(core[0]).getY());
                    helper.assertTrue(site.car.erector().jaws() == 0, "jaws left open");
                    helper.assertTrue(site.level.getBlockState(site.at(30, 5, 16)).isAir() && site.level.getBlockState(site.at(20, 1, 15)).isAir(), "footing left");
                    site.end();
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = "rocket_build_car_gone", timeoutTicks = 12000)
    public static void aTransporterGoneMidLiftSendsTheLoadBack(GameTestHelper helper) {
        Site site = new Site(helper, 13200);
        Map<UUID, Vec3> seen = new LinkedHashMap<>();
        double[] worst = new double[1];
        boolean[] destroyed = new boolean[1];
        site.lifting(helper)
                .thenExecuteFor(30, () -> {
                    site.power();
                    RailLevel.get(site.level).trains().of(site.car.getUUID()).consist().push(8);
                })
                .thenExecute(() -> helper.assertTrue(site.machine().build().returning(), "not on the way back"))
                .thenWaitUntil(() -> {
                    site.power();
                    for (RocketVehicle part : site.rockets()) {
                        Vec3 was = seen.put(part.getUUID(), part.position());
                        if (was != null) {
                            worst[0] = Math.max(worst[0], was.distanceTo(part.position()));
                        }
                    }
                    helper.assertTrue(!site.machine().build().busy(), "still returning at step " + site.machine().build().step());
                })
                .thenExecute(() -> {
                    helper.assertTrue(worst[0] < 0.4, "a part jumped " + worst[0]);
                    RocketVehicle core = site.rocket(site.machine().build().part("core"));
                    Vec3 stand = HallFrame.of(site.machine()).world(HallProgram.BUILD.stored("core").at());
                    helper.assertTrue(core.held() && core.position().distanceTo(stand) < 0.05, "core not back on its stand: " + core.position() + " " + stand);
                    helper.assertTrue(site.machine().start().getString().equals(said("no_car")), "started without a car");
                    site.car.discard();
                    site.spawnCar();
                })
                .thenWaitUntil(() -> helper.assertTrue(site.car.isRailed(), "second car not railed"))
                .thenIdle(40)
                .thenExecute(() -> helper.assertTrue(site.machine().start().getString().equals(said("started")), "not restarted"))
                .thenWaitUntil(() -> {
                    site.power();
                    helper.assertTrue(site.machine().build().step() >= CORE_LIFTED, "not lifted");
                })
                .thenExecute(() -> site.car.discard())
                .thenWaitUntil(() -> {
                    site.power();
                    helper.assertTrue(!site.machine().build().busy(), "still returning");
                })
                .thenExecute(() -> {
                    helper.assertTrue(site.rockets().size() == 9, "vehicles " + site.rockets().size());
                    helper.assertTrue(site.rocket(site.machine().build().part("core")).held(), "core lost");
                    site.end();
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = "rocket_build_power", timeoutTicks = 6000)
    public static void aPowerCutHoldsTheLoadWhereItIs(GameTestHelper helper) {
        Site site = new Site(helper, 13600);
        Vec3[] load = new Vec3[1];
        int[] step = new int[1];
        site.lifting(helper)
                .thenExecute(site::cut)
                .thenIdle(2)
                .thenExecute(() -> {
                    load[0] = site.rocket(site.machine().build().part("core")).position();
                    step[0] = site.machine().build().step();
                })
                .thenIdle(200)
                .thenExecute(() -> {
                    RocketVehicle core = site.rocket(site.machine().build().part("core"));
                    helper.assertTrue(core.held() && core.position().distanceTo(load[0]) < 1e-3 && site.machine().build().step() == step[0],
                            "moved without power: " + load[0] + " -> " + core.position());
                })
                .thenWaitUntil(() -> {
                    site.power();
                    helper.assertTrue(joined(site, "core"), "did not carry on");
                })
                .thenExecute(site::end)
                .thenSucceed();
    }

    private static String said(String what) {
        return net.minecraft.network.chat.Component.translatable("wfcore.rocket_hall." + what).getString();
    }

    private static boolean joined(Site site, String slot) {
        site.findCar();
        return site.car != null && HallBuild.occupant(site.car, slot) != null;
    }

    private static final class Site {

        final ServerLevel level;
        final BlockPos controller;
        final List<ChunkPos> chunks;
        final GameTestHelper helper;
        RailCar car;

        Site(GameTestHelper helper, int away) {
            this.helper = helper;
            level = helper.getLevel();
            BlockPos from = helper.absolutePos(BlockPos.ZERO);
            controller = new BlockPos((from.getX() >> 4 << 4) + 8, from.getY() + 20, from.getZ() + away >> 4 << 4);
            Set<ChunkPos> set = new LinkedHashSet<>();
            for (int z = -8; z < 150; z += 4) {
                for (int x = 0; x < RocketHall.WIDTH; x++) {
                    set.add(new ChunkPos(at(z, 0, x)));
                }
            }
            chunks = new ArrayList<>(set);
        }

        BlockPos at(int slice, int row, int column) {
            return controller.offset(column - (RocketHall.WIDTH - 1), row - 1, slice);
        }

        RocketHallMachine machine() {
            return level.getBlockEntity(controller) instanceof RocketHallMachine hall ? hall : null;
        }

        /** Hall formed and powered, a transporter on its track inside, all seven parts on their stands. */
        net.minecraft.gametest.framework.GameTestSequence ready(GameTestHelper helper) {
            return helper.startSequence()
                    .thenExecute(() -> ForcedChunks.set(level, chunks, true))
                    .thenWaitUntil(ForcedChunks.ticking(level, chunks))
                    .thenExecute(this::build)
                    .thenWaitUntil(() -> helper.assertTrue(machine().isFormed(), "not formed"))
                    .thenExecute(() -> {
                        power();
                        level.setBlockAndUpdate(at(30, 15, 9), Blocks.AIR.defaultBlockState());
                        level.setBlockAndUpdate(at(30, 15, 9), Site.state(RocketHall.ROOF));
                    })
                    .thenExecuteFor(5, this::power)
                    .thenExecute(() -> {
                        Vec3 from = HallFrame.of(machine()).world(new Vec3(HallProgram.BUILD.car.x, 1, 1));
                        TrainGameTest.lay(helper, from, 140);
                        spawnCar();
                    })
                    .thenWaitUntil(() -> helper.assertTrue(car.isRailed(), "car not railed"))
                    .thenIdle(40)
                    .thenExecute(() -> {
                        Vec3 off = HallFrame.of(machine()).hall(car.position()).subtract(HallProgram.BUILD.car);
                        WFCore.LOGGER.info("HALL car off its nominal place by {}", off);
                        for (String slot : HallProgram.BUILD.order) {
                            machine().put(slot, switch (slot) {
                                case "core" -> "soyuz_core";
                                case "third" -> "soyuz_third_stage";
                                case HallProgram.TOP -> "soyuz_ship";
                                default -> "soyuz_booster";
                            });
                        }
                    })
                    .thenIdle(10);
        }

        /** Started, the core off its stand and in the air. */
        net.minecraft.gametest.framework.GameTestSequence lifting(GameTestHelper helper) {
            return ready(helper)
                    .thenExecute(() -> helper.assertTrue(machine().start().getString().equals(said("started")), "not started"))
                    .thenWaitUntil(() -> {
                        power();
                        helper.assertTrue(machine().build().step() >= CORE_LIFTED, "step " + machine().build().step());
                    });
        }

        void spawnCar() {
            Vec3 at = HallFrame.of(machine()).world(HallProgram.BUILD.car);
            car = TrainGameTest.car(helper, "rail_rocket_erector", at.add(0, 0.2, 0), 0);
        }

        void findCar() {
            if (car != null && level.getEntity(car.getUUID()) instanceof RailCar now) {
                car = now;
            }
        }

        double consistMass() {
            return RailLevel.get(level).trains().of(car.getUUID()).consist().mass(0);
        }

        List<RocketVehicle> rockets() {
            RocketHallMachine hall = machine();
            return level.getEntitiesOfClass(RocketVehicle.class, hall.bounds().inflate(40), RocketVehicle::isAlive);
        }

        RocketVehicle rocket(UUID id) {
            return (RocketVehicle) level.getEntity(id);
        }

        void power() {
            if (MetaMachine.getMachine(level, at(0, 0, 9)) instanceof EnergyHatchPartMachine hatch) {
                hatch.energyContainer.changeEnergy(hatch.energyContainer.getEnergyCapacity());
            }
        }

        void cut() {
            EnergyHatchPartMachine hatch = (EnergyHatchPartMachine) MetaMachine.getMachine(level, at(0, 0, 9));
            hatch.energyContainer.changeEnergy(-hatch.energyContainer.getEnergyStored());
        }

        long loaded() {
            return chunks.stream().filter(c -> level.getChunkSource().getChunkNow(c.x, c.z) != null).count();
        }

        void build() {
            String[][] slices = RocketHall.slices(RocketHall.SOYUZ_BAYS);
            for (int z = 0; z < slices.length; z++) {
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
            BlockState hall = RocketHall.HALL.getBlock().defaultBlockState();
            level.setBlockAndUpdate(controller, hall.hasProperty(BlockStateProperties.FACING) ? hall.setValue(BlockStateProperties.FACING, FRONT)
                    : hall.setValue(BlockStateProperties.HORIZONTAL_FACING, FRONT));
        }

        private static BlockState state(char cell) {
            return switch (cell) {
                case RocketHall.FLOOR, RocketHall.APRON -> WFBlocks.CONCRETE_BASE.get().defaultBlockState();
                case RocketHall.COLUMN -> WFBlocks.REINFORCED_STAINLESS_CASING.get().defaultBlockState();
                case RocketHall.BEAM, RocketHall.PLINTH -> WFBlocks.GALVANIZED_STEEL_CASING.get().defaultBlockState();
                case RocketHall.WALL -> WFBlocks.ALUMINIUM_SHEET_CASING.get().defaultBlockState();
                case RocketHall.ROOF -> ChemicalHelper.getBlock(TagPrefix.frameGt, WFMaterials.GalvanizedSteel).defaultBlockState();
                case RocketHall.DECK -> GTBlocks.CASING_GRATE.getDefaultState();
                default -> Blocks.AIR.defaultBlockState();
            };
        }

        void end() {
            rockets().forEach(RocketVehicle::discard);
            if (car != null) {
                car.discard();
            }
            level.setBlockAndUpdate(controller, Blocks.AIR.defaultBlockState());
            ForcedChunks.set(level, chunks, false);
        }
    }
}
