package com.norwood.wfcore.pipeline;

import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.span.SpanEnds;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** Sneak + soft mallet on a GT fluid pipe face: blocked-face toggle on that face of every pipe in the run (GT adjacency + spans + anchors). */
@EventBusSubscriber(modid = WFCore.MOD_ID)
public final class PipeShutter {

    static final int MAX_PIPES = 4096;

    private PipeShutter() {}

    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isSecondaryUseActive() || !PipeLinking.mallet(event.getItemStack())) return;
        Level level = event.getLevel();
        Direction side = event.getFace();
        if (side == null || !(level.getBlockEntity(event.getPos()) instanceof FluidPipeBlockEntity pipe)
                || !pipe.canHaveBlockedFaces()) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (level.isClientSide) return;
        boolean block = !pipe.isBlocked(side);
        int n = apply(level, event.getPos(), side, block);
        event.getEntity().displayClientMessage(Component.translatable(
                block ? "wfcore.pipeline.shutter.shut" : "wfcore.pipeline.shutter.open", n, side.getName()), true);
    }

    /** Sets {@code side} blocked on every pipe of the run through {@code start}; returns pipes changed. */
    static int apply(Level level, BlockPos start, Direction side, boolean block) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        todo.add(start);
        seen.add(start);
        int changed = 0;
        while (!todo.isEmpty() && seen.size() <= MAX_PIPES) {
            BlockPos at = todo.poll();
            if (!SpanEnds.full(level, at)) continue;
            BlockEntity be = level.getBlockEntity(at);
            if (be instanceof PipeAnchorBlockEntity anchor) {
                visit(anchor.getBlockPos().relative(anchor.back()), seen, todo);
            } else if (be instanceof FluidPipeBlockEntity pipe) {
                if (pipe.canHaveBlockedFaces() && pipe.isBlocked(side) != block) {
                    pipe.setBlocked(side, block);
                    changed++;
                }
                for (Direction d : Direction.values()) {
                    BlockPos n = at.relative(d);
                    if (pipe.isConnected(d) && level.getBlockEntity(n) instanceof FluidPipeBlockEntity np
                            && np.isConnected(d.getOpposite())) visit(n, seen, todo);
                }
            } else continue;
            PipeEnd end = PipeEnd.of(be);
            if (end != null) for (PipeSpan s : end.spans()) visit(s.other, seen, todo);
        }
        return changed;
    }

    private static void visit(BlockPos pos, Set<BlockPos> seen, ArrayDeque<BlockPos> todo) {
        if (seen.add(pos)) todo.add(pos);
    }
}
