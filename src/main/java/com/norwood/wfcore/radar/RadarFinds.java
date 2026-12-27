package com.norwood.wfcore.radar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.world.LevelSavedCache;
import com.norwood.wfcore.radar.math.ClusterData;
import com.norwood.wfcore.radar.math.IntCoord2;
import com.wf.wflib.compat.api.WarforgeCompat;
import com.wf.wflib.recon.api.ReconOwners;
import it.unimi.dsi.fastutil.HashCommon;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

/** Base finds shown on the PDA map: one set per scanning machine, for its owner and the owner's faction. */
@EventBusSubscriber(modid = WFCore.MOD_ID)
public final class RadarFinds extends SavedData {

    public static final long LIFETIME_TICKS = 72_000;
    public static final int ROUGH_RADIUS = 50;
    private static final int ROUGH_CELL = 32;
    /** Offset bounds; {@code max + cell * sqrt2 / 2 < radius} => the base stays inside. */
    private static final int MIN_OFFSET = 10, MAX_OFFSET = 26;
    private static final int MIN_EXACT_RADIUS = 16;
    private static final int SYNC_INTERVAL = 600;
    private static final String DATA_NAME = "wfcore_radar_finds";

    /** @param rough deep scanner circle; {@code value} and {@code players} are 0 */
    public record Area(int x, int z, int radius, boolean rough, int value, int players) {}

    public record Shown(ResourceKey<Level> dimension, Area area) {

        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeResourceKey(dimension);
            buf.writeVarInt(area.x());
            buf.writeVarInt(area.z());
            buf.writeVarInt(area.radius());
            buf.writeBoolean(area.rough());
            buf.writeVarInt(area.value());
            buf.writeVarInt(area.players());
        }

        public static Shown read(RegistryFriendlyByteBuf buf) {
            return new Shown(buf.readResourceKey(Registries.DIMENSION), new Area(buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt()));
        }
    }

    /**
     * @param owner who placed the machine
     * @param land  faction holding the machine's ground, used only without {@code owner}
     */
    public record Scan(@Nullable UUID owner, @Nullable UUID land, long expires, List<Area> areas) {

        public boolean sees(UUID viewer, Function<UUID, UUID> factionOf) {
            if (viewer.equals(owner)) {
                return true;
            }
            UUID side = owner == null ? land : factionOf.apply(owner);
            return side != null && side.equals(factionOf.apply(viewer));
        }
    }

    private static final LevelSavedCache<RadarFinds> CACHE = LevelSavedCache.overworld(DATA_NAME,
            new SavedData.Factory<>(RadarFinds::new, RadarFinds::new));
    /** Last list sent to each online player. */
    private static final Map<UUID, List<Shown>> SENT = new HashMap<>();
    private static volatile boolean syncDue;

    private final Map<GlobalPos, Scan> scans = new HashMap<>();
    private final long salt;

    private RadarFinds() {
        salt = ThreadLocalRandom.current().nextLong();
    }

    private RadarFinds(CompoundTag tag, HolderLookup.Provider registries) {
        salt = tag.getLong("salt");
        for (Tag raw : tag.getList("scans", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) raw;
            List<Area> areas = new ArrayList<>();
            for (Tag rawArea : entry.getList("areas", Tag.TAG_COMPOUND)) {
                CompoundTag area = (CompoundTag) rawArea;
                areas.add(new Area(area.getInt("x"), area.getInt("z"), area.getInt("r"), area.getBoolean("rough"),
                        area.getInt("value"), area.getInt("players")));
            }
            ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION,
                    ResourceLocation.parse(entry.getString("dim")));
            scans.put(GlobalPos.of(dimension, BlockPos.of(entry.getLong("pos"))),
                    new Scan(entry.hasUUID("owner") ? entry.getUUID("owner") : null,
                            entry.hasUUID("land") ? entry.getUUID("land") : null, entry.getLong("expires"), areas));
        }
    }

    public static RadarFinds get(ServerLevel anyLevel) {
        return CACHE.get(anyLevel);
    }

    /** Replaces what the machine at {@code machine} found before. */
    public synchronized void record(ServerLevel level, BlockPos machine, @Nullable UUID owner, RadarProfile profile,
                                    List<ClusterData> clusters) {
        List<Area> areas = new ArrayList<>(clusters.size());
        for (ClusterData cluster : clusters) {
            Area area = profile.deepScanner ? rough(level.dimension(), cluster.centerPoint) : exact(cluster);
            if (!areas.contains(area)) {
                areas.add(area);
            }
        }
        GlobalPos key = GlobalPos.of(level.dimension(), machine.immutable());
        if (areas.isEmpty()) {
            scans.remove(key);
        } else {
            scans.put(key, new Scan(owner, owner == null ? ReconOwners.owningAt(level, machine) : null,
                    now(level.getServer()) + LIFETIME_TICKS, List.copyOf(areas)));
        }
        setDirty();
        syncDue = true;
    }

    private static Area exact(ClusterData cluster) {
        IntCoord2 min = cluster.boundingBox.getMin(), max = cluster.boundingBox.getMax();
        int radius = (int) Math.ceil(Math.hypot(max.getX() - min.getX(), max.getZ() - min.getZ()) / 2);
        return new Area(cluster.centerPoint.getX(), cluster.centerPoint.getZ(), Math.max(MIN_EXACT_RADIUS, radius),
                false, cluster.clusterValue, cluster.playerPopulation);
    }

    /** A function of the grid cell only, so rescans cannot be averaged. */
    private Area rough(ResourceKey<Level> dimension, IntCoord2 base) {
        int cellX = Math.floorDiv(base.getX(), ROUGH_CELL), cellZ = Math.floorDiv(base.getZ(), ROUGH_CELL);
        long cell = ((long) cellX << 32) | (cellZ & 0xFFFFFFFFL);
        Random random = new Random(HashCommon.mix(salt ^ HashCommon.mix(cell)) ^ dimension.location().hashCode());
        double angle = random.nextDouble() * Math.PI * 2;
        double offset = MIN_OFFSET + random.nextDouble() * (MAX_OFFSET - MIN_OFFSET);
        return new Area(cellX * ROUGH_CELL + ROUGH_CELL / 2 + (int) Math.round(Math.cos(angle) * offset),
                cellZ * ROUGH_CELL + ROUGH_CELL / 2 + (int) Math.round(Math.sin(angle) * offset),
                ROUGH_RADIUS, true, 0, 0);
    }

    /** The unexpired finds of one machine. */
    public synchronized List<Area> of(ServerLevel level, BlockPos machine) {
        Scan scan = scans.get(GlobalPos.of(level.dimension(), machine));
        return scan == null || scan.expires() <= now(level.getServer()) ? List.of() : scan.areas();
    }

    public synchronized List<Shown> visible(UUID viewer, Function<UUID, UUID> factionOf, long now) {
        List<Shown> shown = new ArrayList<>();
        scans.forEach((machine, scan) -> {
            if (scan.expires() > now && scan.sees(viewer, factionOf)) {
                for (Area area : scan.areas()) {
                    Shown entry = new Shown(machine.dimension(), area);
                    if (!shown.contains(entry)) {
                        shown.add(entry);
                    }
                }
            }
        });
        return shown;
    }

    /** Exactly what {@code player} is sent. */
    public static List<Shown> visibleTo(ServerPlayer player) {
        return get(player.serverLevel()).visible(player.getUUID(), WarforgeCompat::factionOfPlayer,
                now(player.server));
    }

    private synchronized void prune(long now) {
        if (scans.values().removeIf(scan -> scan.expires() <= now)) {
            setDirty();
        }
    }

    public static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    @Override
    public synchronized CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong("salt", salt);
        ListTag entries = new ListTag();
        scans.forEach((machine, scan) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("dim", machine.dimension().location().toString());
            entry.putLong("pos", machine.pos().asLong());
            if (scan.owner() != null) {
                entry.putUUID("owner", scan.owner());
            }
            if (scan.land() != null) {
                entry.putUUID("land", scan.land());
            }
            entry.putLong("expires", scan.expires());
            ListTag areas = new ListTag();
            for (Area area : scan.areas()) {
                CompoundTag t = new CompoundTag();
                t.putInt("x", area.x());
                t.putInt("z", area.z());
                t.putInt("r", area.radius());
                t.putBoolean("rough", area.rough());
                t.putInt("value", area.value());
                t.putInt("players", area.players());
                areas.add(t);
            }
            entry.put("areas", areas);
            entries.add(entry);
        });
        tag.put("scans", entries);
        return tag;
    }

    private static void sync(ServerPlayer player) {
        List<Shown> shown = visibleTo(player);
        List<Shown> before = SENT.put(player.getUUID(), shown);
        if (!shown.equals(before == null ? List.of() : before)) {
            PacketDistributor.sendToPlayer(player, new RadarFindsMessage(shown));
        }
    }

    @SubscribeEvent
    static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            get(level);
        }
    }

    /** The interval also catches expiry and faction changes. */
    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (!syncDue && server.getTickCount() % SYNC_INTERVAL != 0) {
            return;
        }
        syncDue = false;
        get(server.overworld()).prune(now(server));
        server.getPlayerList().getPlayers().forEach(RadarFinds::sync);
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SENT.remove(player.getUUID());
            sync(player);
        }
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SENT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    static void onServerStopped(ServerStoppedEvent event) {
        SENT.clear();
        syncDue = false;
    }
}
