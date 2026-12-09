package com.norwood.wfcore.powerline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Every pylon's ports + spans, loaded or not: routing needs only inlet and exit chunks loaded.
 * Loaded BE = truth, mirrored on every span change / load; entry dropped on block removal only.
 * Primed on main at level load ({@code DimensionDataStorage} not thread-safe).
 */
public final class PowerLineGraph extends SavedData {

    private static final String NAME = "wfcore_power_lines";
    private static final Map<ServerLevel, PowerLineGraph> LEVELS = new ConcurrentHashMap<>();

    record Pylon(PylonBlockEntity.Port[] ports, List<Span> spans) {

        @Nullable
        Span span(int node, BlockPos other, int otherNode) {
            for (Span s : spans) if (s.is(node, other, otherNode)) return s;
            return null;
        }
    }

    private final Map<BlockPos, Pylon> pylons = new ConcurrentHashMap<>();
    /** AC grid vertices with an open breaker; set whole per grid. */
    private final Set<PowerLineNet.Vertex> tripped = ConcurrentHashMap.newKeySet();
    private ServerLevel level;

    public static PowerLineGraph of(ServerLevel level) {
        PowerLineGraph g = LEVELS.get(level);
        if (g == null) throw new IllegalStateException("power line graph not primed for " + level.dimension());
        return g;
    }

    static void prime(ServerLevel level) {
        PowerLineGraph g = level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(PowerLineGraph::new,
                (tag, registries) -> load(tag)), NAME);
        g.level = level;
        LEVELS.put(level, g);
    }

    static void forget(ServerLevel level) {
        LEVELS.remove(level);
    }

    @Nullable
    Pylon get(BlockPos core) {
        return pylons.get(core);
    }

    void put(BlockPos core, PylonBlockEntity.Port[] ports, List<Span> spans) {
        pylons.put(core.immutable(), new Pylon(ports, spans));
        changed();
    }

    void remove(BlockPos core) {
        if (pylons.remove(core) != null) changed();
    }

    boolean tripped(PowerLineNet.Vertex v) {
        return tripped.contains(v);
    }

    void trip(Collection<PowerLineNet.Vertex> grid) {
        if (tripped.addAll(grid)) setDirty();
    }

    void untrip(Collection<PowerLineNet.Vertex> grid) {
        if (tripped.removeAll(grid)) setDirty();
    }

    private void changed() {
        setDirty();
        PowerLineNet.invalidate(level);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        pylons.forEach((core, p) -> {
            CompoundTag t = new CompoundTag();
            t.putLong("core", core.asLong());
            ListTag ports = new ListTag();
            for (PylonBlockEntity.Port port : p.ports) {
                CompoundTag pt = new CompoundTag();
                pt.putLong("cell", port.cell().asLong());
                pt.putInt("face", port.face().get3DDataValue());
                pt.putInt("nodes", port.nodes());
                ports.add(pt);
            }
            t.put("ports", ports);
            ListTag spans = new ListTag();
            for (Span s : p.spans) spans.add(s.save());
            t.put("spans", spans);
            list.add(t);
        });
        tag.put("pylons", list);
        ListTag trips = new ListTag();
        for (PowerLineNet.Vertex v : tripped) {
            CompoundTag t = new CompoundTag();
            t.putLong("core", v.core().asLong());
            t.putInt("node", v.node());
            trips.add(t);
        }
        tag.put("tripped", trips);
        return tag;
    }

    private static PowerLineGraph load(CompoundTag tag) {
        PowerLineGraph g = new PowerLineGraph();
        ListTag list = tag.getList("pylons", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            BlockPos core = BlockPos.of(t.getLong("core"));
            ListTag pl = t.getList("ports", Tag.TAG_COMPOUND);
            PylonBlockEntity.Port[] ports = new PylonBlockEntity.Port[pl.size()];
            for (int k = 0; k < ports.length; k++) {
                CompoundTag pt = pl.getCompound(k);
                ports[k] = new PylonBlockEntity.Port(BlockPos.of(pt.getLong("cell")),
                        Direction.from3DDataValue(pt.getInt("face")), pt.getInt("nodes"));
            }
            ListTag sl = t.getList("spans", Tag.TAG_COMPOUND);
            List<Span> spans = new ArrayList<>(sl.size());
            for (int k = 0; k < sl.size(); k++) {
                Span s = Span.load(sl.getCompound(k), core, null);
                if (s != null) spans.add(s);
            }
            g.pylons.put(core, new Pylon(ports, List.copyOf(spans)));
        }
        ListTag trips = tag.getList("tripped", Tag.TAG_COMPOUND);
        for (int i = 0; i < trips.size(); i++) {
            CompoundTag t = trips.getCompound(i);
            g.tripped.add(new PowerLineNet.Vertex(BlockPos.of(t.getLong("core")), t.getInt("node")));
        }
        return g;
    }
}
