package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.utils.GTUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

import com.norwood.wfcore.api.capability.IACEnergyContainer;
import com.norwood.wfcore.common.capability.WFCapabilities;
import com.norwood.wfcore.span.SpanEnds;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

/**
 * AC: same walk, {@code ac} routes only follow AC spans; cost = distance, capacity = thinnest span (flat EU/t,
 * shared per tick through {@link SpanState#acHeadroom}), no voltage loss. Port = {@link IACEnergyContainer}.
 * GT pipenets adjacency-only => spans cannot be GT nodes. Port = {@link IEnergyContainer} bridging GT nets;
 * {@link #transfer} = GT {@code EnergyNetHandler#acceptEnergyFromNetwork}, spans in place of cables.
 * Graph vertex = (pylon, node), walked over {@link PowerLineGraph}: intermediate pylons may be unloaded; exit
 * machine must be loaded. Divergence: spans whose owner is unloaded never burn (heat lands on detached state).
 * Re-entry guard per grid per thread (GT: per handler); grid = vertices joined by spans or a shared port.
 * Route cache invalidated by replacement.
 * Cross-region by design, as GT EnergyNet (threading-eval audit/gregtech.md 1.4-1.7).
 */
public final class PowerLineNet {

    private static final Map<ServerLevel, PowerLineNet> NETS = new ConcurrentHashMap<>();
    private static final ThreadLocal<List<Vertex>> TRANSFERRING = ThreadLocal.withInitial(ArrayList::new);
    private static final ThreadLocal<List<Vertex>> TRANSFERRING_AC = ThreadLocal.withInitial(ArrayList::new);

    private final ServerLevel level;
    private volatile Map<PylonBlockEntity.Port, Routes> routes = new ConcurrentHashMap<>();

    private PowerLineNet(ServerLevel level) {
        this.level = level;
    }

    public static PowerLineNet of(ServerLevel level) {
        return NETS.computeIfAbsent(level, PowerLineNet::new);
    }

    static void forget(ServerLevel level) {
        NETS.remove(level);
        LineFeeds.forget(level);
    }

    public static void invalidate(ServerLevel level) {
        PowerLineNet net = NETS.get(level);
        if (net != null) net.routes = new ConcurrentHashMap<>();
    }

    record Vertex(BlockPos core, int node) implements Comparable<Vertex> {
        @Override
        public int compareTo(Vertex o) {
            int c = core.compareTo(o.core);
            return c != 0 ? c : Integer.compare(node, o.node);
        }
    }

    record Route(BlockPos cell, Direction face, Span[] spans, long maxLoss, long capacity, int distance) {}

    record Routes(Vertex grid, Set<Vertex> members, boolean ac, List<Route> list) {}

    long transfer(BlockPos core, PylonBlockEntity.Port in, long voltage, long amperage) {
        Routes r = routes(core, in);
        if (r.ac) return 0;
        List<Vertex> active = TRANSFERRING.get();
        if (active.contains(r.grid)) return 0;
        active.add(r.grid);
        try {
            long amperesUsed = 0;
            for (Route path : r.list) {
                if (path.maxLoss >= voltage) continue;
                if (path.cell.equals(in.cell()) && path.face == in.face()) continue;

                Direction facing = path.face.getOpposite();
                BlockPos at = path.cell.relative(path.face);
                if (!SpanEnds.full(level, at)) continue;
                IEnergyContainer dest = GTCapabilityHelper.getEnergyContainer(level, at, facing);
                if (dest == null || !dest.inputsEnergy(facing) || dest.getEnergyCanBeInserted() <= 0) continue;

                long pathVoltage = voltage - path.maxLoss;
                boolean broken = false;
                for (Span span : path.spans) {
                    if (span.voltage < voltage) {
                        int heat = (int) (Math.log(
                                GTUtil.getTierByVoltage(voltage) - GTUtil.getTierByVoltage(span.voltage)) * 45 + 36.5);
                        span.state.applyHeat(heat);
                        broken = span.state.removed;
                        if (broken) break;
                        pathVoltage = Math.min(span.voltage, pathVoltage);
                    }
                }
                if (broken) continue;

                long amps = dest.acceptEnergyFromNetwork(facing, pathVoltage, amperage - amperesUsed);
                if (amps == 0) continue;

                amperesUsed += amps;
                LineFeeds.note(level, in.cell(), path.cell);
                long voltageTraveled = voltage;
                for (Span span : path.spans) {
                    voltageTraveled -= span.loss;
                    if (voltageTraveled <= 0) break;
                    if (!span.state.removed) span.state.incrementAmperage(level, amps, voltageTraveled, span.amperage);
                }
                if (amperage == amperesUsed) break;
            }
            return amperesUsed;
        } finally {
            active.remove(active.size() - 1);
        }
    }

    long transferAc(BlockPos core, PylonBlockEntity.Port in, long amount, boolean simulate) {
        Routes r = routes(core, in);
        if (!r.ac || amount <= 0 || anyTripped(r)) return 0;
        List<Vertex> active = TRANSFERRING_AC.get();
        if (active.contains(r.grid)) return 0;
        active.add(r.grid);
        try {
            long moved = 0;
            for (Route path : r.list) {
                if (path.cell.equals(in.cell()) && path.face == in.face()) continue;
                IACEnergyContainer dest = acExit(path);
                if (dest == null) continue;
                long want = Math.min(amount - moved, path.capacity);
                for (Span span : path.spans) want = Math.min(want, span.state.acHeadroom(level, span.throughput));
                if (want <= 0) continue;
                long took = dest.acceptEnergy(path.face.getOpposite(), want, simulate);
                if (took <= 0) continue;
                if (!simulate) {
                    for (Span span : path.spans) span.state.acUse(level, took);
                    LineFeeds.note(level, in.cell(), path.cell);
                }
                moved += took;
                if (moved >= amount) break;
            }
            return moved;
        } finally {
            active.remove(active.size() - 1);
        }
    }

    boolean hasAcDestination(BlockPos core, PylonBlockEntity.Port in) {
        Routes r = routes(core, in);
        if (!r.ac) return false;
        for (Route path : r.list) {
            if (path.cell.equals(in.cell()) && path.face == in.face()) continue;
            IACEnergyContainer dest = acExit(path);
            if (dest != null) return true;
        }
        return false;
    }

    @Nullable
    private IACEnergyContainer acExit(Route path) {
        Direction facing = path.face.getOpposite();
        BlockPos at = path.cell.relative(path.face);
        if (!SpanEnds.full(level, at)) return null;
        IACEnergyContainer dest = level.getCapability(WFCapabilities.CAPABILITY_AC_ENERGY, at, facing);
        return dest != null && dest.inputsAC(facing) ? dest : null;
    }

    private Routes routes(BlockPos core, PylonBlockEntity.Port in) {
        Map<PylonBlockEntity.Port, Routes> map = routes;
        Routes r = map.get(in);
        if (r == null) {
            r = build(core, in.nodes());
            Routes raced = map.putIfAbsent(in, r);
            if (raced != null) r = raced;
        }
        return r;
    }

    private record Visit(Vertex at, int distance, long loss, long capacity, Span[] spans) {}

    /**
     * Every port feeding a reached node is an exit, nearest first, once; container resolved per transfer.
     * GT cable joins its net 1 tick after placement => probing here caches a missing exit.
     */
    private Routes build(BlockPos core, int nodes) {
        PowerLineGraph graph = PowerLineGraph.of(level);
        List<Route> out = new ArrayList<>();
        Set<PylonBlockEntity.Port> exits = new HashSet<>();
        Object2IntOpenHashMap<Vertex> best = new Object2IntOpenHashMap<>();
        best.defaultReturnValue(Integer.MAX_VALUE);
        PriorityQueue<Visit> queue = new PriorityQueue<>(Comparator.comparingInt(Visit::distance));
        List<Vertex> starts = new ArrayList<>();
        boolean ac = false;
        PowerLineGraph.Pylon origin = graph.get(core);
        if (origin != null) {
            for (Span s : origin.spans()) {
                if ((nodes >> s.node & 1) != 0) ac = s.ac();
            }
        }
        for (int n = 0; nodes >> n != 0; n++) {
            if ((nodes >> n & 1) == 0) continue;
            Vertex v = new Vertex(core, n);
            starts.add(v);
            queue.add(new Visit(v, 0, 0, Long.MAX_VALUE, new Span[0]));
            best.put(v, 0);
        }

        while (!queue.isEmpty()) {
            Visit v = queue.poll();
            if (v.distance > best.getInt(v.at)) continue;
            PowerLineGraph.Pylon pylon = graph.get(v.at.core);
            if (pylon == null) continue;

            for (PylonBlockEntity.Port port : pylon.ports()) {
                if ((port.nodes() >> v.at.node & 1) != 0 && exits.add(port)) {
                    out.add(new Route(port.cell(), port.face(), v.spans, v.loss, v.capacity, v.distance));
                }
            }

            for (Span span : pylon.spans()) {
                if (span.node != v.at.node) continue;
                Span owned = owned(graph, v.at.core, span);
                if (owned == null || owned.ac() != ac) continue;
                Vertex far = new Vertex(span.other, span.otherNode);
                int d = v.distance + span.length;
                if (d >= best.getInt(far)) continue;
                best.put(far, d);
                Span[] path = Arrays.copyOf(v.spans, v.spans.length + 1);
                path[v.spans.length] = owned;
                queue.add(new Visit(far, d, v.loss + owned.loss, Math.min(v.capacity, owned.throughput), path));
            }
        }
        Set<Vertex> members = members(graph, starts);
        return new Routes(least(members), members, ac, List.copyOf(out));
    }

    /**
     * Live owner-end of {@code span} held at {@code holder}; null unless both ends list it and it has not burned.
     * Cut with the far end unloaded => far record stale until both load; one-sided entry never routes.
     */
    private static Span owned(PowerLineGraph graph, BlockPos holder, Span span) {
        PowerLineGraph.Pylon far = graph.get(span.other);
        Span back = far == null ? null : far.span(span.otherNode, holder, span.node);
        if (back == null) return null;
        Span own = span.state != null ? span : back;
        return own.state == null || own.state.removed ? null : own;
    }

    private static Vertex least(Set<Vertex> members) {
        Vertex least = null;
        for (Vertex v : members) if (least == null || v.compareTo(least) < 0) least = v;
        return least;
    }

    /** Grid of {@code starts}: spans plus port bonds between nodes of one pylon. */
    private static Set<Vertex> members(PowerLineGraph graph, List<Vertex> starts) {
        Set<Vertex> seen = new HashSet<>(starts);
        ArrayDeque<Vertex> open = new ArrayDeque<>(starts);
        Set<Vertex> out = new HashSet<>();
        while (!open.isEmpty()) {
            Vertex v = open.poll();
            PowerLineGraph.Pylon pylon = graph.get(v.core);
            if (pylon == null) continue;
            out.add(v);
            for (PylonBlockEntity.Port port : pylon.ports()) {
                if ((port.nodes() >> v.node & 1) == 0) continue;
                for (int n = 0; port.nodes() >> n != 0; n++) {
                    Vertex bonded = new Vertex(v.core, n);
                    if ((port.nodes() >> n & 1) != 0 && seen.add(bonded)) open.add(bonded);
                }
            }
            for (Span span : pylon.spans()) {
                if (span.node != v.node || owned(graph, v.core, span) == null) continue;
                Vertex far = new Vertex(span.other, span.otherNode);
                if (seen.add(far)) open.add(far);
            }
        }
        return out;
    }

    private boolean anyTripped(Routes r) {
        PowerLineGraph graph = PowerLineGraph.of(level);
        for (Vertex v : r.members) if (graph.tripped(v)) return true;
        return false;
    }

    boolean tripped(BlockPos core, PylonBlockEntity.Port in) {
        return anyTripped(routes(core, in));
    }

    /** Opens the breaker of {@code in}'s AC grid. */
    void trip(BlockPos core, PylonBlockEntity.Port in) {
        PowerLineGraph.of(level).trip(routes(core, in).members);
    }

    void reset(BlockPos core, PylonBlockEntity.Port in) {
        PowerLineGraph.of(level).untrip(routes(core, in).members);
    }

    /** Opens every grid that {@code nodes} of {@code core} belong to. */
    void trip(BlockPos core, int nodes) {
        List<Vertex> starts = new ArrayList<>();
        for (int n = 0; nodes >> n != 0; n++) if ((nodes >> n & 1) != 0) starts.add(new Vertex(core, n));
        PowerLineGraph graph = PowerLineGraph.of(level);
        graph.trip(members(graph, starts));
    }
}
