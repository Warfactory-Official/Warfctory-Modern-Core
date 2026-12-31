package com.norwood.wfcore.bombcore;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.norwood.wfcore.common.world.LevelSavedCache;
import com.wf.wflib.compat.api.WarforgeCompat;
import com.wf.wflib.world.api.KnownSites;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;

/** Every live bomb core and every faction's small nukes. Server thread. */
public final class BombLedger extends SavedData {

    /** {@code site}: where it lies until someone pulls it out; y = {@link #UNPLACED} before its chunk is first loaded. */
    private record Entry(CoreTraits core, @Nullable BlockPos site) {}

    private record Stock(UUID holder, int count) {}

    private static final int UNPLACED = Integer.MIN_VALUE;
    private static final LevelSavedCache<BombLedger> CACHE = LevelSavedCache.overworld("wfcore_bomb_cores",
            new SavedData.Factory<>(BombLedger::new, BombLedger::load));

    private final Map<UUID, Entry> cores = new LinkedHashMap<>();
    private final Map<GlobalPos, Stock> stocks = new HashMap<>();
    /** Set by the first bomb casing ever placed: no core appears before anyone can use one. */
    private boolean open;
    private long next;

    public static BombLedger get(ServerLevel level) {
        return CACHE.get(level);
    }

    public int size() {
        return cores.size();
    }

    public boolean alive(@Nullable CoreTraits core) {
        return core != null && cores.containsKey(core.id());
    }

    public CoreTraits mint(ServerLevel level, @Nullable BlockPos site) {
        RandomSource random = level.random;
        CoreTraits core = new CoreTraits(UUID.randomUUID(), random.nextLong(),
                level.getServer().overworld().getGameTime() + BombConfig.coreTicks());
        cores.put(core.id(), new Entry(core, site));
        setDirty();
        return core;
    }

    public void end(CoreTraits core) {
        cores.remove(core.id());
        setDirty();
    }

    public void open() {
        if (!open) {
            open = true;
            setDirty();
        }
    }

    /** The core lying at {@code pos}, which then belongs to whoever took it. */
    @Nullable
    public CoreTraits take(BlockPos pos) {
        for (Entry e : cores.values()) {
            if (pos.equals(e.site)) {
                cores.put(e.core.id(), new Entry(e.core, null));
                setDirty();
                return e.core;
            }
        }
        return null;
    }

    public void tick(MinecraftServer server) {
        ServerLevel level = server.overworld();
        long now = level.getGameTime();
        if (cores.values().removeIf(e -> e.core.expires() <= now)) {
            setDirty();
        }
        for (Entry e : List.copyOf(cores.values())) {
            if (e.site != null && e.site.getY() == UNPLACED) {
                settle(level, e);
            }
        }
        if (open && cores.size() < BombConfig.CORES.get() && now >= next && drop(server)) {
            next = now + BombConfig.coreTicks() / (2L * BombConfig.CORES.get());
        }
    }

    /** @return false when no known site has unclaimed ground beside it */
    public boolean drop(MinecraftServer server) {
        ServerLevel level = server.overworld();
        BlockPos at = choose(level);
        if (at == null) {
            return false;
        }
        mint(level, at);
        server.getPlayerList().broadcastSystemMessage(Component.translatable("wfcore.bomb.core_fell",
                Math.round(at.getX() / 256.0) * 256, Math.round(at.getZ() / 256.0) * 256), false);
        return true;
    }

    public List<Component> describe() {
        return cores.values().stream().<Component>map(e -> e.site == null
                ? Component.translatable("wfcore.bomb.list.taken", e.core.id().toString())
                : Component.translatable("wfcore.bomb.list.lying", e.core.id().toString(), e.site.getX(), e.site.getZ(),
                        e.site.getY() == UNPLACED ? "-" : String.valueOf(e.site.getY()))).toList();
    }

    private void settle(ServerLevel level, Entry e) {
        BlockPos at = e.site;
        if (!level.isLoaded(at.atY(level.getSeaLevel()))) {
            return;
        }
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.OCEAN_FLOOR, at);
        level.setBlockAndUpdate(ground, BombContent.FALLEN_CORE.getDefaultState());
        cores.put(e.core.id(), new Entry(e.core, ground));
        setDirty();
    }

    /** Unclaimed ground beside a random site players know of. */
    @Nullable
    private static BlockPos choose(ServerLevel level) {
        List<BlockPos> sites = KnownSites.centres(level.getServer());
        if (sites.isEmpty()) {
            return null;
        }
        RandomSource random = level.random;
        for (int i = 0; i < 24; i++) {
            BlockPos site = sites.get(random.nextInt(sites.size()));
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = 96 + random.nextInt(160);
            BlockPos at = new BlockPos(site.getX() + (int) (Math.cos(angle) * distance), UNPLACED,
                    site.getZ() + (int) (Math.sin(angle) * distance));
            if (WarforgeCompat.factionClaiming(level, at.atY(level.getSeaLevel())) == null) {
                return at;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ small nukes

    /** {@code holder}'s small nukes outside the factory at {@code except}. */
    public int smallNukes(UUID holder, GlobalPos except) {
        int n = 0;
        for (Map.Entry<GlobalPos, Stock> e : stocks.entrySet()) {
            if (e.getValue().holder.equals(holder) && !e.getKey().equals(except)) {
                n += e.getValue().count;
            }
        }
        return n;
    }

    public void stock(GlobalPos factory, UUID holder, int count) {
        Stock now = count == 0 ? null : new Stock(holder, count);
        Stock was = now == null ? stocks.remove(factory) : stocks.put(factory, now);
        if (now == null ? was != null : !now.equals(was)) {
            setDirty();
        }
    }

    // ------------------------------------------------------------------ save

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean("open", open);
        tag.putLong("next", next);
        ListTag list = new ListTag();
        for (Entry e : cores.values()) {
            CompoundTag t = new CompoundTag();
            t.put("core", CoreTraits.CODEC.encodeStart(NbtOps.INSTANCE, e.core).getOrThrow());
            if (e.site != null) {
                t.putLong("xz", BlockPos.asLong(e.site.getX(), 0, e.site.getZ()));
                t.putInt("y", e.site.getY());
            }
            list.add(t);
        }
        tag.put("cores", list);
        ListTag held = new ListTag();
        stocks.forEach((pos, stock) -> {
            CompoundTag t = new CompoundTag();
            t.put("pos", GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, pos).getOrThrow());
            t.put("holder", UUIDUtil.CODEC.encodeStart(NbtOps.INSTANCE, stock.holder).getOrThrow());
            t.putInt("count", stock.count);
            held.add(t);
        });
        tag.put("small_nukes", held);
        return tag;
    }

    static BombLedger load(CompoundTag tag, HolderLookup.Provider registries) {
        BombLedger ledger = new BombLedger();
        ledger.open = tag.getBoolean("open");
        ledger.next = tag.getLong("next");
        for (Tag entry : tag.getList("cores", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) entry;
            CoreTraits core = CoreTraits.CODEC.parse(NbtOps.INSTANCE, t.get("core")).getOrThrow();
            BlockPos site = t.contains("y") ? BlockPos.of(t.getLong("xz")).atY(t.getInt("y")) : null;
            ledger.cores.put(core.id(), new Entry(core, site));
        }
        for (Tag entry : tag.getList("small_nukes", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) entry;
            ledger.stocks.put(GlobalPos.CODEC.parse(NbtOps.INSTANCE, t.get("pos")).getOrThrow(),
                    new Stock(UUIDUtil.CODEC.parse(NbtOps.INSTANCE, t.get("holder")).getOrThrow(), t.getInt("count")));
        }
        return ledger;
    }
}
