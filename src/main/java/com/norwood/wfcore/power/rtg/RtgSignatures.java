package com.norwood.wfcore.power.rtg;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;

import com.norwood.wfcore.WFCore;
import com.wf.wflib.recon.api.ContactClass;
import com.wf.wflib.recon.api.Signature;
import com.wf.wflib.recon.api.TargetSink;
import com.wf.wflib.recon.api.TargetSnapshot;
import com.wf.wflib.recon.api.TargetSource;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Loaded RTG hatches with pellets, as warm structures on thermal sensors. Written from any region thread. */
@EventBusSubscriber(modid = WFCore.MOD_ID)
public final class RtgSignatures implements TargetSource {

    private static final Map<ServerLevel, Map<BlockPos, Float>> HOT = new ConcurrentHashMap<>();
    /** Keeps block ids apart from the entity and sim ids of other sources. */
    private static final long ID_SPACE = 0x7274_0000_0000_0000L;

    static void put(ServerLevel level, BlockPos pos, float thermal) {
        HOT.computeIfAbsent(level, key -> new ConcurrentHashMap<>()).put(pos.immutable(), thermal);
    }

    static void remove(ServerLevel level, BlockPos pos) {
        Map<BlockPos, Float> hot = HOT.get(level);
        if (hot != null) hot.remove(pos);
    }

    public static long id(BlockPos pos) {
        return ID_SPACE ^ pos.asLong();
    }

    @Override
    public void collect(ServerLevel level, AABB volume, TargetSink sink) {
        Map<BlockPos, Float> hot = HOT.get(level);
        if (hot == null) return;
        hot.forEach((pos, thermal) -> {
            double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
            if (!volume.contains(x, y, z)) return;
            sink.accept(TargetSnapshot.of(id(pos), ContactClass.STRUCTURE, x, y, z, 0, 0, 0,
                    new Signature(0, 0, thermal, 0, 0), 0L, false));
        });
    }

    @SubscribeEvent
    static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) HOT.remove(level);
    }
}
