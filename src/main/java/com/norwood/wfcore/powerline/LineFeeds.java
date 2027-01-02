package com.norwood.wfcore.powerline;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;

/** Which chunks sent power over pylon lines into which, and when last. */
public final class LineFeeds {

    private static final Map<ServerLevel, Map<Long, Map<Long, Long>>> LEVELS = new ConcurrentHashMap<>();

    private LineFeeds() {}

    static void note(ServerLevel level, BlockPos from, BlockPos to) {
        LEVELS.computeIfAbsent(level, l -> new ConcurrentHashMap<>())
                .computeIfAbsent(ChunkPos.asLong(to), c -> new ConcurrentHashMap<>())
                .put(ChunkPos.asLong(from), level.getGameTime());
    }

    /** Adds the chunks that sent power into {@code chunks}, with the game time of the last delivery. */
    public static void into(ServerLevel level, LongSet chunks, Map<Long, Long> out) {
        Map<Long, Map<Long, Long>> fed = LEVELS.get(level);
        if (fed == null) {
            return;
        }
        for (LongIterator it = chunks.iterator(); it.hasNext();) {
            fed.getOrDefault(it.nextLong(), Map.of()).forEach((from, at) -> out.merge(from, at, Math::max));
        }
    }

    static void forget(ServerLevel level) {
        LEVELS.remove(level);
    }
}
