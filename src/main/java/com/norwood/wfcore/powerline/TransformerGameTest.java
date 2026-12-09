package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.transfer.fluid.FluidHandlerList;
import com.gregtechceu.gtceu.utils.ExtendedUseOnContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.machine.ACHatchPartMachine;
import com.norwood.wfcore.common.machine.TransformerHeat;
import com.norwood.wfcore.common.machine.TransformerRig;

import java.util.List;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class TransformerGameTest {

    private static final String ARENA = AcPowerGameTest.ARENA;
    private static final long LOAD = 32768;

    /** Bare DC buffer. */
    static final class Buf implements IEnergyContainer {

        long stored;
        final long capacity;

        Buf(long stored, long capacity) {
            this.stored = stored;
            this.capacity = capacity;
        }

        @Override
        public long acceptEnergyFromNetwork(Direction side, long voltage, long amperage) {
            return 0;
        }

        @Override
        public boolean inputsEnergy(Direction side) {
            return true;
        }

        @Override
        public long changeEnergy(long diff) {
            long next = Math.max(0, Math.min(capacity, stored + diff));
            long applied = next - stored;
            stored = next;
            return applied;
        }

        @Override
        public long getEnergyStored() {
            return stored;
        }

        @Override
        public long getEnergyCapacity() {
            return capacity;
        }

        @Override
        public long getInputAmperage() {
            return 1;
        }

        @Override
        public long getInputVoltage() {
            return 1;
        }
    }

    private record Line(ACHatchPartMachine out, ACHatchPartMachine in, PylonBlockEntity a, PylonBlockEntity b) {}

    private static Line line(GameTestHelper h, ACConductor wire) {
        PylonBlockEntity a = PowerLineGameTest.pylon(h, 6, 1, 4, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = PowerLineGameTest.pylon(h, 16, 1, 4, PylonKind.PYLON_WOOD);
        ACHatchPartMachine out = AcPowerGameTest.hatch(h, 5, 1, 4, true, Direction.EAST);
        ACHatchPartMachine in = AcPowerGameTest.hatch(h, 17, 1, 4, false, Direction.WEST);
        AcPowerGameTest.linkAc(a, 0, b, 0, wire);
        return new Line(out, in, a, b);
    }

    private static TransformerRig rigOut(Line line, Buf dc) {
        TransformerRig rig = new TransformerRig();
        rig.powerInput = dc;
        rig.acOut = line.out;
        return rig;
    }

    /** Uncooled load heats the transformer and drops conversion efficiency; coolant restores it. */
    @GameTest(template = ARENA, timeoutTicks = 1200)
    public static void transformerHeatsUnderLoadAndCoolantRestoresIt(GameTestHelper h) {
        Line line = line(h, ACConductor.ACCC);
        Buf dc = new Buf(0, 1_000_000);
        TransformerRig rig = rigOut(line, dc);
        FluidTank water = new FluidTank(10_000_000);
        water.setFluid(new FluidStack(Fluids.WATER, 10_000_000));
        double[] eta = new double[3];
        int[] tick = { 0 };
        h.onEachTick(() -> {
            int t = tick[0]++;
            line.in.drainBuffer(line.in.getStored());
            if (t < 400) {
                dc.stored = LOAD;
                long before = dc.stored, acBefore = line.in.getStored();
                rig.tick(true);
                long acDelivered = line.in.getStored() - acBefore, dcUsed = before - dc.stored;
                double ratio = dcUsed == 0 ? 0 : (double) acDelivered / dcUsed;
                if (t == 2) eta[0] = ratio;
                if (t == 399) eta[1] = ratio;
                if (t == 399) {
                    h.assertTrue(rig.heat.temperature() > TransformerHeat.T_AMB + 30, "T " + rig.heat.temperature());
                    h.assertTrue(eta[0] > 0.975, "cold eta " + eta[0]);
                    h.assertTrue(eta[1] < eta[0] - 0.03, "hot eta " + eta[1] + " vs cold " + eta[0]);
                    rig.coolantInput = new FluidHandlerList(List.of(water));
                }
            } else if (t < 800) {
                dc.stored = LOAD;
                long before = dc.stored, acBefore = line.in.getStored();
                rig.tick(true);
                if (t == 799) {
                    double ratio = (double) (line.in.getStored() - acBefore) / (before - dc.stored);
                    eta[2] = ratio;
                    h.assertTrue(ratio > 0.97, "cooled eta " + ratio);
                    h.assertTrue(rig.heat.temperature() < TransformerHeat.T_AMB + 5, "T " + rig.heat.temperature());
                    h.assertTrue(water.getFluidAmount() < 10_000_000, "no coolant drawn");
                    h.succeed();
                }
            }
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void lightLoadStaysColdAndDrawsNoCoolant(GameTestHelper h) {
        Line line = line(h, ACConductor.ACCC);
        Buf dc = new Buf(0, 1_000_000);
        TransformerRig rig = rigOut(line, dc);
        FluidTank water = new FluidTank(1_000_000);
        water.setFluid(new FluidStack(Fluids.WATER, 1_000_000));
        rig.coolantInput = new FluidHandlerList(List.of(water));
        int[] tick = { 0 };
        h.onEachTick(() -> {
            line.in.drainBuffer(line.in.getStored());
            dc.stored = 500;
            rig.tick(true);
            if (++tick[0] == 300) {
                h.assertTrue(rig.heat.temperature() < TransformerHeat.T_AMB + TransformerHeat.COOL_BAND,
                        "T " + rig.heat.temperature());
                h.assertTrue(water.getFluidAmount() == 1_000_000, "coolant drawn at light load");
                h.succeed();
            }
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 600)
    public static void overheatedTransformerTripsBreakerAndResetsManually(GameTestHelper h) {
        Line line = line(h, ACConductor.ACCC);
        Buf dc = new Buf(0, 10_000_000);
        TransformerRig rig = rigOut(line, dc);
        rig.heat.set(480);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        int[] tick = { 0 };
        boolean[] tripped = { false }, reset = { false };
        h.onEachTick(() -> {
            line.in.drainBuffer(line.in.getStored());
            if (!tripped[0]) {
                dc.stored = 60_000;
                rig.tick(true);
                if (line.out.breakerOpen()) {
                    tripped[0] = true;
                    h.assertTrue(rig.heat.overheated(), "tripped below T_max: " + rig.heat.temperature());
                }
                h.assertTrue(tick[0]++ < 100, "never tripped, T " + rig.heat.temperature());
                return;
            }
            if (!reset[0]) {
                reset[0] = true;
                dc.stored = 60_000;
                rig.tick(true);
                h.assertTrue(rig.status == TransformerRig.STATUS_TRIPPED, "status " + rig.status);
                h.assertTrue(dc.stored == 60_000, "converted while tripped");
                rig.heat.set(300);
                BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(line.out.getBlockPos()), Direction.EAST,
                        line.out.getBlockPos(), false);
                InteractionResult r = line.out.onUse(new ExtendedUseOnContext(player, InteractionHand.MAIN_HAND, hit));
                h.assertTrue(r == InteractionResult.CONSUME, "use result " + r);
                h.assertTrue(!line.out.breakerOpen(), "breaker still open after manual reset");
            } else {
                dc.stored = 60_000;
                rig.tick(true);
                h.assertTrue(dc.stored < 60_000, "no conversion after reset");
                h.succeed();
            }
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void autoResetTimerClosesTheBreaker(GameTestHelper h) {
        Line line = line(h, ACConductor.ACCC);
        line.out.trip();
        line.out.setAutoResetSetting(1);
        h.runAfterDelay(50, () -> h.assertTrue(line.out.breakerOpen(), "reset early"));
        h.runAfterDelay(150, () -> {
            h.assertTrue(!line.out.breakerOpen(), "auto-reset never fired");
            h.assertTrue(line.out.pushAC(100, false) == 100, "push after auto-reset");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void openBreakerBlocksPushAndAccept(GameTestHelper h) {
        Line line = line(h, ACConductor.ACCC);
        h.runAfterDelay(2, () -> {
            line.in.trip();
            h.assertTrue(line.out.pushAC(100, false) == 0, "input breaker open yet energy delivered");
            h.assertTrue(line.in.getStored() == 0, "stored " + line.in.getStored());
            line.in.reset();
            line.out.trip();
            h.assertTrue(line.out.pushAC(100, false) == 0, "output breaker open yet pushed");
            h.assertTrue(line.out.reset(), "reset refused");
            h.assertTrue(line.out.pushAC(100, false) == 100, "closed breaker blocks");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void lineTripKillsTheGridUntilAHatchResets(GameTestHelper h) {
        Line line = line(h, ACConductor.ACCC);
        h.runAfterDelay(2, () -> {
            line.a.tripLine();
            h.assertTrue(line.out.isTripped() && line.in.isTripped(), "hatches do not see the line trip");
            h.assertTrue(line.out.pushAC(100, false) == 0, "tripped line carried energy");
            h.assertTrue(line.out.reset(), "reset refused");
            h.assertTrue(!line.in.isTripped(), "far hatch still tripped after the grid reset");
        });
        h.runAfterDelay(4, () -> {
            h.assertTrue(line.out.pushAC(100, false) == 100, "reset line carries nothing");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void acToDcConvertsAtEfficiency(GameTestHelper h) {
        Line line = line(h, ACConductor.ACCC);
        Buf dc = new Buf(0, 1_000_000);
        TransformerRig rig = new TransformerRig();
        rig.powerOutput = dc;
        rig.acIn = line.in;
        h.runAfterDelay(2, () -> {
            h.assertTrue(line.out.pushAC(10_000, false) == 10_000, "feed");
        });
        h.runAfterDelay(4, () -> {
            rig.tick(true);
            long expected = (long) Math.floor(10_000 * TransformerHeat.ETA_MAX);
            h.assertTrue(dc.stored == expected, "dc " + dc.stored + " != " + expected);
            h.assertTrue(line.in.getStored() == 0, "left " + line.in.getStored());
            h.assertTrue(rig.heatIn > 0, "no heat from the loss");
            h.succeed();
        });
    }
}
