package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.utils.GTUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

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

/**
 * GT pipenets adjacency-only => spans cannot be GT nodes. Port = {@link IEnergyContainer} bridging GT nets;
 * {@link #transfer} = GT {@code EnergyNetHandler#acceptEnergyFromNetwork}, spans in place of cables.
 * Graph vertex = (pylon, node). Re-entry guard per grid per thread (GT: per handler); grid = vertices joined by
 * spans or a shared port. Route cache invalidated by replacement.
 * Cross-region by design, as GT EnergyNet (threading-eval audit/gregtech.md 1.4-1.7).
 */
public final class PowerLineNet {

    private static final Map<ServerLevel, PowerLineNet> NETS = new ConcurrentHashMap<>();
    private static final ThreadLocal<List<Vertex>> TRANSFERRING = ThreadLocal.withInitial(ArrayList::new);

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

    record Route(BlockPos cell, Direction face, Span[] spans, long maxLoss, int distance) {}

    record Routes(Vertex grid, List<Route> list) {}

    long transfer(BlockPos core, PylonBlockEntity.Port in, long voltage, long amperage) {
        Routes r = routes(core, in);
        List<Vertex> active = TRANSFERRING.get();
        if (active.contains(r.grid)) return 0;
        active.add(r.grid);
        try {
            long amperesUsed = 0;
            for (Route path : r.list) {
                if (path.maxLoss >= voltage) continue;
                if (path.cell.equals(in.cell()) && path.face == in.face()) continue;

                Direction facing = path.face.getOpposite();
                IEnergyContainer dest = GTCapabilityHelper.getEnergyContainer(level, path.cell.relative(path.face),
                        facing);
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

    private record Visit(Vertex at, int distance, long loss, Span[] spans) {}

    /**
     * Every port feeding a reached node is an exit, nearest first, once; container resolved per transfer.
     * GT cable joins its net 1 tick after placement => probing here caches a missing exit.
     */
    private Routes build(BlockPos core, int nodes) {
        List<Route> out = new ArrayList<>();
        Set<PylonBlockEntity.Port> exits = new HashSet<>();
        Object2IntOpenHashMap<Vertex> best = new Object2IntOpenHashMap<>();
        best.defaultReturnValue(Integer.MAX_VALUE);
        PriorityQueue<Visit> queue = new PriorityQueue<>(Comparator.comparingInt(Visit::distance));
        List<Vertex> starts = new ArrayList<>();
        for (int n = 0; nodes >> n != 0; n++) {
            if ((nodes >> n & 1) == 0) continue;
            Vertex v = new Vertex(core, n);
            starts.add(v);
            queue.add(new Visit(v, 0, 0, new Span[0]));
            best.put(v, 0);
        }

        while (!queue.isEmpty()) {
            Visit v = queue.poll();
            if (v.distance > best.getInt(v.at)) continue;
            PylonBlockEntity pylon = PylonBlockEntity.loaded(level, v.at.core);
            if (pylon == null) continue;

            for (PylonBlockEntity.Port port : pylon.ports()) {
                if ((port.nodes() >> v.at.node & 1) != 0 && exits.add(port)) {
                    out.add(new Route(port.cell(), port.face(), v.spans, v.loss, v.distance));
                }
            }

            for (Span span : pylon.spans()) {
                if (span.node != v.at.node) continue;
                Span owned = owned(v.at.core, span);
                if (owned == null) continue;
                Vertex far = new Vertex(span.other, span.otherNode);
                int d = v.distance + span.length;
                if (d >= best.getInt(far)) continue;
                best.put(far, d);
                Span[] path = Arrays.copyOf(v.spans, v.spans.length + 1);
                path[v.spans.length] = owned;
                queue.add(new Visit(far, d, v.loss + owned.loss, path));
            }
        }
        return new Routes(grid(starts), List.copyOf(out));
    }

    /** Live owner-end of {@code span} held at {@code holder}; null if either end is missing or the span burned. */
    private Span owned(BlockPos holder, Span span) {
        if (span.state != null) return span.state.removed ? null : span;
        PylonBlockEntity far = PylonBlockEntity.loaded(level, span.other);
        Span back = far == null ? null : far.span(span.otherNode, holder, span.node);
        return back == null || back.state == null || back.state.removed ? null : back;
    }

    /** Least vertex of the grid: spans plus port bonds between nodes of one pylon. */
    private Vertex grid(List<Vertex> starts) {
        Set<Vertex> seen = new HashSet<>(starts);
        ArrayDeque<Vertex> open = new ArrayDeque<>(starts);
        Vertex least = null;
        while (!open.isEmpty()) {
            Vertex v = open.poll();
            PylonBlockEntity pylon = PylonBlockEntity.loaded(level, v.core);
            if (pylon == null) continue;
            if (least == null || v.compareTo(least) < 0) least = v;
            for (PylonBlockEntity.Port port : pylon.ports()) {
                if ((port.nodes() >> v.node & 1) == 0) continue;
                for (int n = 0; port.nodes() >> n != 0; n++) {
                    Vertex bonded = new Vertex(v.core, n);
                    if ((port.nodes() >> n & 1) != 0 && seen.add(bonded)) open.add(bonded);
                }
            }
            for (Span span : pylon.spans()) {
                if (span.node != v.node || owned(v.core, span) == null) continue;
                Vertex far = new Vertex(span.other, span.otherNode);
                if (seen.add(far)) open.add(far);
            }
        }
        return least;
    }
}
