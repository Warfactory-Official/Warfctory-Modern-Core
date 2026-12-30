package com.norwood.wfcore.reactor.pwr;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorTestRig;
import com.norwood.wfcore.reactor.SteamGrade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class PwrCoolantGameTest {

    private static final String BATCH = "reactor_pwr_coolant";
    /** 175 cells inside the example at 500 mB each. */
    private static final int CHARGE = 87_500;

    private static IFluidHandler tank(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.NORTH);
    }

    private static int held(GameTestHelper helper, BlockPos pos, Fluid fluid) {
        FluidStack stack = tank(helper, pos).getFluidInTank(0);
        return stack.is(fluid) ? stack.getAmount() : 0;
    }

    private static void fill(GameTestHelper helper, BlockPos pos, Fluid fluid, int amount) {
        tank(helper, pos).fill(new FluidStack(fluid, amount), FluidAction.EXECUTE);
    }

    private static void empty(GameTestHelper helper, BlockPos pos) {
        tank(helper, pos).drain(Integer.MAX_VALUE, FluidAction.EXECUTE);
    }

    /** Full but for what the last tick sent out. */
    private static boolean full(PwrGameTest.Core core) {
        return core.reactor().charge() > CHARGE - 500;
    }

    /** An input hatch gives nothing back to pipes. */
    private static void clear(GameTestHelper helper, BlockPos pos) {
        ((FluidHatchPartMachine) helper.getLevel().getBlockEntity(pos)).tank.getStorages()[0].setFluid(FluidStack.EMPTY);
    }

    private static Fluid sodium() {
        return PwrCoolant.cold("liquid_sodium");
    }

    private static Fluid heavy() {
        return PwrCoolant.cold("heavy_water");
    }

    private static Fluid hot(Fluid cold) {
        return PwrCoolant.hot(PwrCoolant.of(cold));
    }

    /** The showcase core, warm, with its loop served by hand: cold in, everything out again. */
    private static PwrGameTest.Core loop(GameTestHelper helper, Fluid coolant, double heat, double hull, Consumer<PwrGameTest.Core> each) {
        PwrGameTest.Core core = PwrGameTest.fullPower(helper, "meu", 0);
        core.heat(heat, hull, 200_000);
        helper.onEachTick(() -> {
            fill(helper, core.water(), coolant, 8_000);
            each.accept(core);
            empty(helper, core.steam());
        });
        return core;
    }

    private static void carries(GameTestHelper helper, Fluid coolant, double warm, double hull, double least, double most) {
        int[] out = { 0 };
        double[] heat = { 0 };
        boolean[] counting = { false };
        PwrGameTest.Core core = loop(helper, coolant, warm, hull, plant -> {
            if (!counting[0]) return;
            out[0] += held(helper, plant.steam(), hot(coolant));
            heat[0] += plant.reactor().steamEuPerTick();
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(full(core), "charge " + core.reactor().charge()))
                .thenIdle(600)
                .thenExecute(() -> counting[0] = true)
                .thenIdle(100)
                .thenExecute(() -> {
                    double each = PwrCoolant.of(coolant).get(PwrCoolant.HEAT_PER_MB), steam = core.reactor().steamEuPerTick();
                    double danger = core.reactor().dangerFraction();
                    WFCore.LOGGER.info("PWR on {}: {} EU/t, heat {}", coolant, steam, danger);
                    helper.assertTrue(steam > least && steam < most && danger < 0.7, "heat flow " + steam + ", heat " + danger);
                    helper.assertTrue(Math.abs(out[0] * each - heat[0]) < 0.02 * heat[0], out[0] + " mB for " + heat[0] + " EU");
                    helper.assertTrue(core.reactor().readout(PwrMachine.FILL) == 1000 &&
                            core.reactor().readout(PwrMachine.LOOP) == PwrMachine.LOOP_CLOSED, "readout");
                    core.reactor().setWorkingEnabled(false);
                })
                .thenIdle(200)
                .thenExecute(() -> {
                    helper.assertTrue(core.reactor().heatPerTick() < 1, "SCRAM leaves " + core.reactor().heatPerTick());
                    helper.assertTrue(core.reactor().charge() > CHARGE - 1_000, "SCRAM lost coolant");
                    core.reactor().eject();
                })
                .thenSucceed();
    }

    /** Water gives about 14 000 here. */
    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 1_500)
    public static void heavyWaterGivesMorePower(GameTestHelper helper) {
        carries(helper, heavy(), 0.58, 0.46, 17_000, 18_800);
    }

    /** As much heat as water, far colder than water would be. */
    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 1_500)
    public static void sodiumCoolsWithoutModerating(GameTestHelper helper) {
        carries(helper, sodium(), 0.42, 0.34, 13_000, 15_000);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void doesNotMixCoolants(GameTestHelper helper) {
        PwrGameTest.Core core = PwrGameTest.fullPower(helper, "meu", 100);
        boolean[] pumping = { true };
        helper.onEachTick(() -> {
            if (pumping[0] && core.reactor().charge() < 16_000) fill(helper, core.water(), sodium(), 8_000);
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(core.reactor().charge() >= 16_000 && held(helper, core.water(), sodium()) == 0, "not filled"))
                .thenExecute(() -> {
                    pumping[0] = false;
                    fill(helper, core.water(), heavy(), 8_000);
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(held(helper, core.water(), heavy()) == 8_000, "took heavy water into sodium");
                    clear(helper, core.water());
                    fill(helper, core.water(), Fluids.WATER, 8_000);
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(held(helper, core.water(), Fluids.WATER) == 8_000,
                            "took water into sodium: " + tank(helper, core.water()).getFluidInTank(0) + ", charge " + core.reactor().charge());
                    core.reactor().toggleDrain();
                    helper.assertTrue(!core.reactor().draining(), "drains while running");
                    core.reactor().setWorkingEnabled(false);
                    core.reactor().toggleDrain();
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    int out = held(helper, core.steam(), sodium());
                    helper.assertTrue(out > 0 && core.reactor().charge() + out == 16_000, "drained " + out + ", left " + core.reactor().charge());
                })
                .thenWaitUntil(() -> {
                    empty(helper, core.steam());
                    helper.assertTrue(core.reactor().charge() == 0, "still " + core.reactor().charge());
                })
                .thenExecute(() -> {
                    clear(helper, core.water());
                    fill(helper, core.water(), heavy(), 8_000);
                    core.reactor().setWorkingEnabled(true);
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(core.reactor().charge() == 8_000, "empty vessel did not take heavy water");
                    core.reactor().setWorkingEnabled(false);
                    core.reactor().eject();
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void coolantSurvivesReload(GameTestHelper helper) {
        PwrGameTest.Core core = PwrGameTest.fullPower(helper, "meu", 100);
        fill(helper, core.water(), sodium(), 8_000);
        helper.runAfterDelay(10, () -> {
            var registries = helper.getLevel().registryAccess();
            CompoundTag saved = core.reactor().saveWithFullMetadata(registries);
            core.reactor().setWorkingEnabled(false);
            core.reactor().toggleDrain();
            helper.runAfterDelay(10, () -> {
                helper.assertTrue(core.reactor().charge() == 0, "not drained");
                empty(helper, core.steam());
                core.reactor().loadWithComponents(saved, registries);
                helper.assertTrue(core.reactor().charge() == 8_000, "charge lost: " + core.reactor().charge());
                fill(helper, core.water(), Fluids.WATER, 8_000);
                helper.runAfterDelay(10, () -> {
                    helper.assertTrue(held(helper, core.water(), Fluids.WATER) == 8_000 && core.reactor().readout(PwrMachine.LOOP) == PwrMachine.LOOP_CLOSED,
                            "forgot it runs on sodium");
                    core.reactor().eject();
                    helper.succeed();
                });
            });
        });
    }

    /** The coolant supply stops: the vessel runs out and heats. */
    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 1_500)
    public static void lostCoolantRaisesHeat(GameTestHelper helper) {
        boolean[] pumping = { true };
        PwrGameTest.Core core = PwrGameTest.fullPower(helper, "meu", 0);
        core.heat(0.42, 0.34, 200_000);
        helper.onEachTick(() -> {
            if (pumping[0]) fill(helper, core.water(), sodium(), 8_000);
            empty(helper, core.steam());
        });
        double[] before = { 0 };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(full(core), "not filled"))
                .thenIdle(100)
                .thenExecute(() -> {
                    before[0] = core.reactor().hullHeat();
                    pumping[0] = false;
                    clear(helper, core.water());
                })
                .thenIdle(1_000)
                .thenExecute(() -> {
                    helper.assertTrue(core.reactor().isFormed() && core.reactor().hullHeat() > 1.15 * before[0], "hull " + before[0] + " to " + core.reactor().hullHeat());
                    helper.assertTrue(core.reactor().readout(PwrMachine.FILL) < PwrMachine.LOW_FILL, "no warning");
                    core.reactor().setWorkingEnabled(false);
                    core.reactor().eject();
                })
                .thenSucceed();
    }

    private static final class Melt {

        float power;
        int fires;
    }

    /** Melts a tiny core with {@code coolant} inside. */
    private static void melt(GameTestHelper helper, Fluid coolant, boolean wet, Consumer<Melt> then) {
        double blast = PwrContent.BLAST.get(), release = PwrContent.RELEASE.get();
        String[][] slices = PwrGameTest.slices(PwrShape.EXAMPLE, (x, y, z) -> y == 0 && x >= 2 && x < 5 && z < 3 ? 'F' :
                y == 0 && z == 3 && x == 2 ? 'R' : y == 0 && z == 3 && x == 3 ? 'Q' : ' ');
        PwrMachine reactor = PwrGameTest.place(helper, new BlockPos(20, 2, 4), slices, GTValues.LV);
        BlockPos in = reactor.cell(2, 0, 0), fuel = reactor.cell(3, 1, 1);
        var rods = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, reactor.cell(0, 0, 0), Direction.NORTH);
        rods.insertItem(0, new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.get(WFCore.id("pwr_rod_heu235"))), false);
        if (coolant != Fluids.WATER) fill(helper, in, coolant, 8_000);
        BlockPos pool = reactor.cell(-1, 1, 3);
        if (wet) {
            helper.getLevel().setBlockAndUpdate(pool.below(), Blocks.STONE.defaultBlockState());
            helper.getLevel().setBlockAndUpdate(pool, Blocks.WATER.defaultBlockState());
        }
        Melt melt = new Melt();
        Consumer<ExplosionEvent.Start> ear = event -> {
            if (event.getExplosion().center().distanceTo(fuel.getCenter()) < 8) melt.power = event.getExplosion().radius();
        };
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    PwrContent.TUNING.set("meltdown_blast", 1);
                    PwrContent.TUNING.set("meltdown_release_rad", 1);
                    NeoForge.EVENT_BUS.addListener(ExplosionEvent.Start.class, ear);
                    var registries = helper.getLevel().registryAccess();
                    CompoundTag saved = reactor.saveWithFullMetadata(registries);
                    saved.putDouble("coreHeat", 2 * reactor.coreCapacity());
                    reactor.loadWithComponents(saved, registries);
                })
                .thenWaitUntil(() -> helper.assertTrue(helper.getLevel().getBlockState(fuel).is(ReactorContent.CORIUM.get()), "no corium"))
                .thenExecute(() -> {
                    NeoForge.EVENT_BUS.unregister(ear);
                    PwrContent.TUNING.set("meltdown_blast", blast);
                    PwrContent.TUNING.set("meltdown_release_rad", release);
                    for (BlockPos pos : BlockPos.withinManhattan(fuel, 10, 10, 10)) {
                        BlockState state = helper.getLevel().getBlockState(pos);
                        if (state.is(Blocks.FIRE)) melt.fires++;
                        if (state.is(Blocks.FIRE) || state.is(Blocks.WATER) || state.is(ReactorContent.CORIUM.get())) {
                            helper.getLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                        }
                    }
                    then.accept(melt);
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_melt_water", timeoutTicks = 200)
    public static void waterMeltdownBlast(GameTestHelper helper) {
        melt(helper, Fluids.WATER, false, melt -> helper.assertTrue(melt.power == 1, "blast " + melt.power));
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_melt_sodium", timeoutTicks = 200)
    public static void sodiumMeltdownBurnsAndBlastsHarder(GameTestHelper helper) {
        melt(helper, sodium(), false, melt -> helper.assertTrue(melt.power > 1.3 && melt.power < 1.5 && melt.fires > 20,
                "blast " + melt.power + ", fires " + melt.fires));
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_melt_wet", timeoutTicks = 200)
    public static void sodiumOnWaterIsWorse(GameTestHelper helper) {
        melt(helper, sodium(), true, melt -> helper.assertTrue(melt.power > 2, "blast " + melt.power));
    }

    /** Roof hatch first in the list of the steam side, floor hatches for coolant and water. */
    private record Exchanger(CoolantExchanger machine, BlockPos hot, BlockPos water, BlockPos cold, BlockPos steam) {}

    private static Exchanger exchanger(GameTestHelper helper, BlockPos base) {
        String[][] slices = { { "CCC", "WSW", "TTT" }, { "CCC", "WXW", "TTT" }, { "CCC", "WWW", "TTT" } };
        Map<Character, BlockState> palette = new HashMap<>();
        BlockState casing = PwrContent.CASING.getDefaultState();
        palette.put('C', casing);
        palette.put('T', casing);
        palette.put('W', GTBlocks.CASING_LAMINATED_GLASS.getDefaultState());
        palette.put('S', CoolantExchanger.EXCHANGER.get().defaultBlockState());
        palette.put('X', PwrContent.HEAT_EXCHANGER.getDefaultState());
        BlockState in = GTMachines.FLUID_IMPORT_HATCH[GTValues.IV].getBlock().defaultBlockState();
        BlockState out = GTMachines.FLUID_EXPORT_HATCH[GTValues.IV].getBlock().defaultBlockState();
        CoolantExchanger machine = ReactorTestRig.build(helper, base, CoolantExchanger.class, slices, palette,
                Map.of('C', List.of(in, out, in), 'T', List.of(out)));
        helper.assertTrue(machine.isFormed(), "exchanger did not form");
        BlockPos origin = helper.absolutePos(base);
        return new Exchanger(machine, origin, origin.east(2), origin.east(), origin.above(2));
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void exchangerMakesSteamAndKeepsCoolant(GameTestHelper helper) {
        Exchanger plant = exchanger(helper, new BlockPos(2, 2, 2));
        fill(helper, plant.hot(), hot(heavy()), 6_000);
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(held(helper, plant.hot(), hot(heavy())) == 6_000, "ran without water");
                    fill(helper, plant.water(), GTMaterials.DistilledWater.getFluid(), 8_000);
                })
                .thenWaitUntil(() -> helper.assertTrue(held(helper, plant.hot(), hot(heavy())) == 0, "hot coolant left"))
                .thenIdle(15)
                .thenExecute(() -> {
                    helper.assertTrue(held(helper, plant.cold(), heavy()) == 6_000, "cold " + held(helper, plant.cold(), heavy()));
                    int steam = held(helper, plant.steam(), SteamGrade.SUPERHEATED.fluid());
                    int water = 8_000 - held(helper, plant.water(), GTMaterials.DistilledWater.getFluid());
                    double expected = 6_000 * 80 * 0.97 / 8;
                    helper.assertTrue(Math.abs(steam - expected) <= 1, "steam " + steam + " of " + expected);
                    helper.assertTrue(Math.abs(water - steam / 10.0) <= 1, "water " + water);
                })
                .thenSucceed();
    }

    private static FluidPipeBlockEntity pipe(GameTestHelper helper, BlockPos at) {
        helper.getLevel().setBlockAndUpdate(at, BuiltInRegistries.BLOCK
                .get(ResourceLocation.parse("gtceu:stainless_steel_large_fluid_pipe")).defaultBlockState());
        return (FluidPipeBlockEntity) helper.getLevel().getBlockEntity(at);
    }

    /** Lays connected pipe along {@code path}, open into the block before the first and after the last. */
    private static List<FluidPipeBlockEntity> run(GameTestHelper helper, List<BlockPos> path) {
        List<FluidPipeBlockEntity> pipes = new ArrayList<>();
        for (int i = 1; i < path.size() - 1; i++) pipes.add(pipe(helper, path.get(i)));
        for (int i = 1; i < path.size() - 1; i++) {
            PipeBlockEntity<?, ?> pipe = pipes.get(i - 1);
            for (BlockPos next : new BlockPos[] { path.get(i - 1), path.get(i + 1) }) {
                pipe.setConnection(Direction.getNearest(next.getX() - path.get(i).getX(), 0, next.getZ() - path.get(i).getZ()), true, false);
            }
        }
        return pipes;
    }

    /** Reactor, exchanger and ordinary pipes; only water is supplied and steam taken away. */
    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_loop", timeoutTicks = 2_500)
    public static void closedLoopHoldsItsSodium(GameTestHelper helper) {
        PwrGameTest.Core core = PwrGameTest.build(helper, new BlockPos(2, 2, 4), PwrShape.EXAMPLE, (x, y, z) -> {
            String[][] layers = { OUTER, INNER, MIDDLE, INNER, OUTER };
            return layers[z][y].charAt(x);
        });
        Exchanger exchanger = exchanger(helper, new BlockPos(15, 2, 4));
        BlockPos in = core.water(), out = core.steam();

        List<BlockPos> hotPath = new ArrayList<>(List.of(out));
        for (BlockPos at = out.north(); at.getX() <= exchanger.hot().getX(); at = at.east()) hotPath.add(at);
        hotPath.add(exchanger.hot());
        List<BlockPos> coldPath = new ArrayList<>(List.of(exchanger.cold(), exchanger.cold().north()));
        for (BlockPos at = exchanger.cold().north(2); at.getX() >= in.getX(); at = at.west()) coldPath.add(at);
        coldPath.add(in.north());
        coldPath.add(in);
        List<FluidPipeBlockEntity> pipes = new ArrayList<>(run(helper, hotPath));
        pipes.addAll(run(helper, coldPath));

        Fluid cold = sodium(), warm = hot(cold);
        int[] added = { 0 };
        core.load("meu", 36);
        core.reactor().setRodTarget(0);
        core.heat(0.42, 0.34, 200_000);
        Runnable serve = () -> {
            fill(helper, exchanger.water(), GTMaterials.DistilledWater.getFluid(), 64_000);
            empty(helper, exchanger.steam());
        };
        helper.onEachTick(() -> {
            serve.run();
            if (added[0] < 120_000) {
                added[0] += tank(helper, in).fill(new FluidStack(cold, 120_000 - added[0]), FluidAction.EXECUTE);
            }
        });
        Runnable count = () -> {
            int total = core.reactor().charge();
            for (BlockPos pos : new BlockPos[] { in, out, exchanger.hot(), exchanger.cold() }) total += held(helper, pos, cold) + held(helper, pos, warm);
            for (FluidPipeBlockEntity pipe : pipes) {
                for (FluidStack stack : pipe.getContainedFluids()) {
                    if (stack.is(cold) || stack.is(warm)) total += stack.getAmount();
                }
            }
            helper.assertTrue(total == added[0], "sodium " + total + " of " + added[0]);
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(full(core), "charge " + core.reactor().charge()))
                .thenIdle(400)
                .thenExecute(count)
                .thenIdle(400)
                .thenExecute(count)
                .thenExecute(() -> {
                    double steam = core.reactor().steamEuPerTick(), danger = core.reactor().dangerFraction();
                    WFCore.LOGGER.info("PWR closed loop: {} EU/t, heat {}, exchanger {} EU/t, charge {}", steam, danger,
                            exchanger.machine().readout(CoolantExchanger.STEAM_EU), core.reactor().charge());
                    helper.assertTrue(steam > 12_000 && danger < 0.7 && core.reactor().charge() > 0.9 * CHARGE,
                            "unstable: " + steam + ", " + danger + ", " + core.reactor().charge());
                    helper.assertTrue(exchanger.machine().readout(CoolantExchanger.STEAM_EU) > 11_000, "exchanger behind");
                    core.reactor().setWorkingEnabled(false);
                    core.reactor().eject();
                })
                .thenSucceed();
    }

    private static final String[] OUTER = { "NNHRHNN", "NNHNHNN", "NNNXNNN", "NNNHNNN", "NNXXXNN" };
    private static final String[] INNER = { "FFNFNFF", "FHHNHHF", "FNXRXNF", "XNNNNNX", "FNFFFNF" };
    private static final String[] MIDDLE = { "XFHFHFX", "HNFRFNH", "NHNQNHN", "NRNXNRN", "RNFFFNR" };
}
