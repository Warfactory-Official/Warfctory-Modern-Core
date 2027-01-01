package com.norwood.wfcore.integration.combinedassault.rocket.pad;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ExplosionEvent;

import com.norwood.wfcore.WFCore;

import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Keeps a wrecked site's foundations through the one blast that follows at once: their casings are shared with
 * other structures, too weak for it.
 */
@EventBusSubscriber(modid = WFCore.MOD_ID)
public final class BlastShield {

    private record Shield(Level level, Vec3 blast, Set<BlockPos> keep) {}

    @Nullable
    private static volatile Shield shield;

    private BlastShield() {}

    static void raise(ServerLevel level, Vec3 blast, Set<BlockPos> keep) {
        shield = new Shield(level, blast, keep);
    }

    @SubscribeEvent
    public static void onDetonate(ExplosionEvent.Detonate event) {
        Shield up = shield;
        if (up != null && up.level == event.getLevel() && up.blast.equals(event.getExplosion().center())) {
            event.getAffectedBlocks().removeAll(up.keep);
            shield = null;
        }
    }
}
