package com.norwood.wfcore.power.greenhouse;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import com.norwood.wfcore.power.engine.EngineMachine;
import com.norwood.wfcore.power.engine.PortableEngineMachine;
import com.norwood.wfcore.power.gas_turbine.GasTurbineMachine;
import com.norwood.wfcore.power.heat.HeatBed;
import com.norwood.wfcore.power.heat.HeaterMachine;

/** Machines whose exhaust crops and air filters breathe. */
public final class Exhaust {

    private Exhaust() {}

    static boolean near(ServerLevel level, BlockPos at, int reach) {
        return count(level, at, reach, 1) > 0;
    }

    /** Machines that burn within {@code reach} of {@code at}, counted up to {@code most}. */
    public static int count(ServerLevel level, BlockPos at, int reach, int most) {
        int found = 0;
        for (int x = SectionPos.blockToSectionCoord(at.getX() - reach); x <= SectionPos.blockToSectionCoord(at.getX() + reach); x++) {
            for (int z = SectionPos.blockToSectionCoord(at.getZ() - reach); z <= SectionPos.blockToSectionCoord(at.getZ() + reach); z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (BlockEntity machine : chunk.getBlockEntities().values()) if (burns(machine) && machine.getBlockPos().closerThan(at, reach) && ++found == most) return found;
            }
        }
        return found;
    }

    private static boolean burns(BlockEntity machine) {
        if (machine instanceof HeaterMachine bed) return bed.kind != HeatBed.ELECTRIC && bed.isBurning();
        if (machine instanceof EngineMachine engine) return engine.readout().rpm() > 0;
        if (machine instanceof PortableEngineMachine engine) return engine.readout().rpm() > 0;
        return machine instanceof GasTurbineMachine turbine && turbine.isBurning();
    }
}
