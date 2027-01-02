package com.norwood.wfcore.sensor;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.world.LevelSavedCache;
import com.norwood.wfcore.powerline.LineFeeds;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;

/**
 * Chunks that running stations keep loaded: their own, and the sending ends of the power lines that feed them.
 * Stations write from any thread; tickets change on the server thread only.
 */
@EventBusSubscriber(modid = WFCore.MOD_ID)
public final class StationChunks extends SavedData {

    /** @param feeders sending chunk -> when it last delivered */
    record Hold(long netId, long since, long lastRun, long[] own, Map<Long, Long> feeders) {}

    /** This class' own record, not NeoForge's, decides after a restart. */
    public static final TicketController TICKETS = new TicketController(WFCore.id("stations"),
            (level, helper) -> List.copyOf(helper.getBlockTickets().keySet()).forEach(helper::removeAllTickets));

    private static final LevelSavedCache<StationChunks> CACHE = LevelSavedCache.perLevel("wfcore_station_chunks",
            new SavedData.Factory<>(StationChunks::new, StationChunks::load));
    private static final int APPLY = 20;

    private final Map<Long, Hold> holds = new ConcurrentHashMap<>();
    private final Map<Long, LongSet> held = new ConcurrentHashMap<>();

    public static StationChunks get(ServerLevel level) {
        return CACHE.get(level);
    }

    /** @param own chunks of its controller and hatches */
    void keep(ServerLevel level, BlockPos pos, long netId, LongSet own) {
        long now = level.getGameTime();
        Hold was = holds.get(pos.asLong());
        Map<Long, Long> feeders = was == null ? new HashMap<>() : new HashMap<>(was.feeders);
        LineFeeds.into(level, around(own, 1), feeders);
        feeders.values().removeIf(at -> lapsed(at, now));
        holds.put(pos.asLong(), new Hold(netId, was == null || was.netId != netId ? now : was.since, now, own.toLongArray(), feeders));
        setDirty();
    }

    void drop(BlockPos pos) {
        if (holds.remove(pos.asLong()) != null) {
            setDirty();
        }
    }

    boolean holds(BlockPos pos) {
        return held.containsKey(pos.asLong());
    }

    LongSet chunksOf(BlockPos pos) {
        return held.getOrDefault(pos.asLong(), LongSets.EMPTY_SET);
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Pre event) {
        if (event.getLevel() instanceof ServerLevel level && level.getGameTime() % APPLY == 0) {
            get(level).apply(level);
        }
    }

    private void apply(ServerLevel level) {
        if (holds.isEmpty() && held.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        if (holds.values().removeIf(hold -> lapsed(hold.lastRun, now))) {
            setDirty();
        }
        Map<Long, LongSet> wanted = SensorConfig.KEEP_LOADED.get() ? wanted(holds, SensorConfig.KEEP_MOST.get(), SensorConfig.KEEP_FEEDER.get()) : Map.of();
        for (Map.Entry<Long, LongSet> one : List.copyOf(held.entrySet())) {
            change(level, one.getKey(), one.getValue(), wanted.getOrDefault(one.getKey(), LongSets.EMPTY_SET), false);
        }
        wanted.forEach((owner, chunks) -> change(level, owner, chunks, held.getOrDefault(owner, LongSets.EMPTY_SET), true));
        held.keySet().retainAll(wanted.keySet());
        held.putAll(wanted);
    }

    private static void change(ServerLevel level, long owner, LongSet from, LongSet without, boolean add) {
        for (LongIterator it = from.iterator(); it.hasNext();) {
            long chunk = it.nextLong();
            if (!without.contains(chunk)) {
                TICKETS.forceChunk(level, BlockPos.of(owner), ChunkPos.getX(chunk), ChunkPos.getZ(chunk), add, true);
            }
        }
    }

    /** The oldest {@code most} of each network. */
    static Map<Long, LongSet> wanted(Map<Long, Hold> holds, int most, int feederRadius) {
        Map<Long, LongSet> out = new HashMap<>();
        Map<Long, Integer> taken = new HashMap<>();
        holds.entrySet().stream()
                .sorted(Comparator.<Map.Entry<Long, Hold>>comparingLong(e -> e.getValue().since).thenComparing(Map.Entry::getKey))
                .filter(e -> taken.merge(e.getValue().netId, 1, Integer::sum) <= most)
                .forEach(e -> {
                    LongSet chunks = around(new LongOpenHashSet(e.getValue().feeders.keySet()), feederRadius);
                    chunks.addAll(new LongOpenHashSet(e.getValue().own));
                    out.put(e.getKey(), chunks);
                });
        return out;
    }

    static boolean lapsed(long at, long now) {
        return now - at > SensorConfig.KEEP_GRACE.get() * 20L;
    }

    private static LongSet around(LongSet chunks, int radius) {
        LongSet out = new LongOpenHashSet();
        for (LongIterator it = chunks.iterator(); it.hasNext();) {
            long chunk = it.nextLong();
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    out.add(ChunkPos.asLong(ChunkPos.getX(chunk) + x, ChunkPos.getZ(chunk) + z));
                }
            }
        }
        return out;
    }

    static StationChunks load(CompoundTag tag, HolderLookup.Provider registries) {
        StationChunks chunks = new StationChunks();
        for (Tag one : tag.getList("stations", Tag.TAG_COMPOUND)) {
            CompoundTag hold = (CompoundTag) one;
            long[] from = hold.getLongArray("feeders"), at = hold.getLongArray("fed");
            Map<Long, Long> feeders = new HashMap<>();
            for (int i = 0; i < from.length; i++) {
                feeders.put(from[i], at[i]);
            }
            chunks.holds.put(hold.getLong("pos"), new Hold(hold.getLong("net"), hold.getLong("since"), hold.getLong("run"), hold.getLongArray("own"), feeders));
        }
        return chunks;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag stations = new ListTag();
        holds.forEach((pos, hold) -> {
            CompoundTag one = new CompoundTag();
            one.putLong("pos", pos);
            one.putLong("net", hold.netId);
            one.putLong("since", hold.since);
            one.putLong("run", hold.lastRun);
            one.putLongArray("own", hold.own);
            List<Long> from = List.copyOf(hold.feeders.keySet());
            one.put("feeders", new LongArrayTag(from));
            one.put("fed", new LongArrayTag(from.stream().map(hold.feeders::get).toList()));
            stations.add(one);
        });
        tag.put("stations", stations);
        return tag;
    }
}
