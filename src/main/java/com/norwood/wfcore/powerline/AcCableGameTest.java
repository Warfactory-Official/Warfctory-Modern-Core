package com.norwood.wfcore.powerline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.machine.ACHatchPartMachine;
import com.norwood.wfcore.common.pipenet.ac.ACPipeBlockEntity;
import com.norwood.wfcore.common.pipenet.ac.ACPipeType;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class AcCableGameTest {

    private static final String ARENA = AcPowerGameTest.ARENA;

    static void acCable(GameTestHelper h, int x, int z, ACPipeType type, Direction... sides) {
        BlockPos rel = new BlockPos(x, 1, z);
        h.setBlock(rel, WFBlocks.AC_PIPES[type.ordinal()].get());
        ACPipeBlockEntity pipe = (ACPipeBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(rel));
        for (Direction d : sides) pipe.setConnection(d, true, false);
    }

    private static final Direction W = Direction.WEST, E = Direction.EAST, N = Direction.NORTH, S = Direction.SOUTH;

    /** Junction at x=5: south spur (5 pipes) beside the longer east run (7 pipes). */
    private static ACHatchPartMachine[] tee(GameTestHelper h, ACPipeType type) {
        ACHatchPartMachine out = AcPowerGameTest.hatch(h, 2, 1, 4, true, E);
        acCable(h, 3, 4, type, W, E);
        acCable(h, 4, 4, type, W, E);
        acCable(h, 5, 4, type, W, E, S);
        acCable(h, 5, 5, type, N, S);
        acCable(h, 5, 6, type, N, S);
        ACHatchPartMachine near = AcPowerGameTest.hatch(h, 5, 1, 7, false, N);
        for (int x = 6; x <= 9; x++) acCable(h, x, 4, type, W, E);
        ACHatchPartMachine far = AcPowerGameTest.hatch(h, 10, 1, 4, false, W);
        return new ACHatchPartMachine[] { out, near, far };
    }

    @GameTest(template = ARENA)
    public static void acCableNetBranchesNearestFirst(GameTestHelper h) {
        ACHatchPartMachine[] t = tee(h, ACPipeType.HEX);
        h.runAfterDelay(3, () -> {
            h.assertTrue(t[0].pushAC(1500, false) == 1500, "pushed");
            h.assertTrue(t[1].getStored() == 1500, "near got " + t[1].getStored());
            h.assertTrue(t[2].getStored() == 0, "far got " + t[2].getStored() + " before near was full");
        });
        h.runAfterDelay(5, () -> {
            t[1].acceptEnergy(Direction.NORTH, 1_000_000, false);
            long before = t[2].getStored();
            h.assertTrue(t[0].pushAC(1500, false) == 1500, "pushed with near full");
            h.assertTrue(t[2].getStored() - before == 1500, "far got " + (t[2].getStored() - before));
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void acCableCapIsTheThinnestPipe(GameTestHelper h) {
        ACHatchPartMachine out = AcPowerGameTest.hatch(h, 2, 1, 4, true, E);
        acCable(h, 3, 4, ACPipeType.HEX, W, E);
        acCable(h, 4, 4, ACPipeType.SINGLE, W, S);
        acCable(h, 4, 5, ACPipeType.HEX, N, E);
        acCable(h, 5, 5, ACPipeType.HEX, W, E);
        ACHatchPartMachine in = AcPowerGameTest.hatch(h, 6, 1, 5, false, W);
        h.runAfterDelay(3, () -> {
            long moved = out.pushAC(1_000_000, false);
            long thin = WFBlocks.AC_PIPES[ACPipeType.SINGLE.ordinal()].get()
                    .createRawData(WFBlocks.AC_PIPES[0].get().defaultBlockState(), null).throughput;
            h.assertTrue(thin == 512, "single throughput " + thin);
            h.assertTrue(moved == thin, "moved " + moved + " != " + thin);
            h.assertTrue(in.getStored() == moved, "lossy " + in.getStored());
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void acCableBridgesAPylonLine(GameTestHelper h) {
        ACHatchPartMachine out = AcPowerGameTest.hatch(h, 4, 1, 4, true, E);
        acCable(h, 5, 4, ACPipeType.HEX, W, E);
        PylonBlockEntity a = PowerLineGameTest.pylon(h, 6, 1, 4, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = PowerLineGameTest.pylon(h, 16, 1, 4, PylonKind.PYLON_WOOD);
        AcPowerGameTest.linkAc(a, 0, b, 0, ACConductor.AAAC);
        acCable(h, 17, 4, ACPipeType.HEX, W, E);
        ACHatchPartMachine in = AcPowerGameTest.hatch(h, 18, 1, 4, false, W);
        h.runAfterDelay(3, () -> {
            long cap = out.pushAC(1_000_000, false);
            h.assertTrue(cap > 0 && cap <= ACConductor.AAAC.throughput, "moved " + cap);
            h.assertTrue(in.getStored() == cap, "lossy " + in.getStored() + " of " + cap);
            h.succeed();
        });
    }
}
