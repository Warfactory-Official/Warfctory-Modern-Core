package com.norwood.wfcore.powerline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

import com.norwood.wfcore.WFCore;

/**
 * Block placed in an AC span's clearance => flashover; explosion near a span => span cut.
 * Gap: growth and worldgen place blocks without {@link BlockEvent.EntityPlaceEvent}.
 */
@EventBusSubscriber(modid = WFCore.MOD_ID)
public final class PowerLineHazards {

    private static final float IGNITE_CHANCE = 0.25f;
    private static final double MAX_CLEARANCE = 2.0;

    private PowerLineHazards() {}

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level) flashover(level, event.getPos(), event.getPlacedBlock());
    }

    static void flashover(ServerLevel level, BlockPos pos, BlockState state) {
        boolean tripped = false;
        for (WireSpanIndex.Entry e : WireSpanIndex.of(level).near(new AABB(pos).inflate(MAX_CLEARANCE + 1))) {
            Span span = e.span();
            if (!span.ac() || !SpanClearance.intrudes(level, pos, state, span, e.holder())) continue;
            tripped = true;
            PylonBlockEntity.atEnd(level, e.holder(), p -> p.flashover(span));
        }
        if (tripped && level.random.nextFloat() < IGNITE_CHANCE) ignite(level, pos);
    }

    private static void ignite(ServerLevel level, BlockPos pos) {
        for (Direction d : Direction.values()) {
            BlockPos at = pos.relative(d);
            if (level.isEmptyBlock(at) && BaseFireBlock.canBePlacedAt(level, at, d)) {
                level.setBlockAndUpdate(at, BaseFireBlock.getState(level, at));
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Vec3 c = event.getExplosion().center();
        double r = event.getExplosion().radius();
        for (WireSpanIndex.Entry e : WireSpanIndex.of(level).near(new AABB(c, c).inflate(r + 1))) {
            Span span = e.span();
            if (distance(span, e.holder(), c) <= r) PylonBlockEntity.sever(level, e.holder(), span);
        }
    }

    private static double distance(Span span, BlockPos holder, Vec3 p) {
        int n = Math.max(4, span.length);
        double best = Double.MAX_VALUE;
        for (int i = 0; i <= n; i++) best = Math.min(best, span.point(holder, (float) i / n).distanceTo(p));
        return best;
    }
}
