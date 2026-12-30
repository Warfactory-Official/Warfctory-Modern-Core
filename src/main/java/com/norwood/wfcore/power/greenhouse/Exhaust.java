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

/** Machines whose exhaust the crops breathe. */
final class Exhaust {

    private Exhaust() {}

    static boolean near(ServerLevel level, BlockPos at, int reach) {
        for (int x = SectionPos.blockToSectionCoord(at.getX() - reach); x <= SectionPos.blockToSectionCoord(at.getX() + reach); x++) {
            for (int z = SectionPos.blockToSectionCoord(at.getZ() - reach); z <= SectionPos.blockToSectionCoord(at.getZ() + reach); z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (BlockEntity machine : chunk.getBlockEntities().values()) if (burns(machine) && machine.getBlockPos().closerThan(at, reach)) return true;
            }
        }
        return false;
    }

    private static boolean burns(BlockEntity machine) {
        if (machine instanceof HeaterMachine bed) return bed.kind != HeatBed.ELECTRIC && bed.isBurning();
        if (machine instanceof EngineMachine engine) return engine.readout().rpm() > 0;
        if (machine instanceof PortableEngineMachine engine) return engine.readout().rpm() > 0;
        return machine instanceof GasTurbineMachine turbine && turbine.isBurning();
    }
}
