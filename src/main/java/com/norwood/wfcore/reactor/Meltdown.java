package com.norwood.wfcore.reactor;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

import com.norwood.wfcore.WFCore;
import com.wf.wflib.radiation.api.RadiationField;

import java.util.Collection;

/** What a reactor leaves behind when it is lost. */
public final class Meltdown {

    private Meltdown() {}

    /**
     * Destroys the reactor: the core turns to corium, the rest goes up in a blast, and the ground is irradiated.
     *
     * @param core      positions that become corium
     * @param power     explosion power; TNT is 4
     * @param radiation one-time release at the centre, RAD
     */
    public static void run(ServerLevel level, BlockPos center, Collection<BlockPos> core, float power, double radiation) {
        WFCore.LOGGER.info("Reactor meltdown at {} in {}: power {}, release {} RAD, {} corium", center,
                level.dimension().location(), power, radiation, core.size());
        for (BlockPos pos : core) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        level.explode(null, center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5, power, true,
                Level.ExplosionInteraction.BLOCK);
        for (BlockPos pos : core) {
            level.setBlockAndUpdate(pos, ReactorContent.CORIUM.getDefaultState());
        }
        RadiationField.source(level, center, radiation, radiation);
    }
}
