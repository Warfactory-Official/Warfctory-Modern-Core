package com.norwood.wfcore.integration.combinedassault.drone.automation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableEnergyContainer;
import com.gregtechceu.gtceu.common.block.CableBlock;
import com.gregtechceu.gtceu.common.blockentity.CableBlockEntity;
import com.gregtechceu.gtceu.common.machine.electric.TransformerMachine;
import com.gregtechceu.gtceu.common.machine.trait.EnvironmentalExplosionTrait;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.utils.GTUtil;

/**
 * What the cables of a site and those they join would carry, against what cables and machines take. Voltage is taken
 * without cable loss, amperage as if every source and machine ran flat out.
 */
final class PowerCheck {

    record Planned(BlockState state, MachineSettings settings) {}

    private record Cable(int open, long volts, long amps) {}

    private record Source(int cable, long volts, long amps) {}

    private record Sink(int cable, BlockPos at, long volts, long amps, boolean explodes) {}

    private record Model(BlockState state, boolean up) {}

    private static final int CABLES = 1 << 18;
    /** Sources x cables worth walking for {@link #warning}. */
    private static final long WALK = 1 << 24;

    private final ServerLevel level;
    private final Map<BlockPos, Planned> plan;
    /** The blocks stand already; only the planned cables are still open-ended. */
    private final boolean built;
    private final Map<Model, BlockEntity> models = new HashMap<>();
    private final Map<BlockPos, Integer> seen = new HashMap<>();

    @Nullable
    String danger;
    @Nullable
    String warning;

    PowerCheck(ServerLevel level, Map<BlockPos, Planned> plan, boolean built) {
        this.level = level;
        this.plan = plan;
        this.built = built;
        for (BlockPos at : plan.keySet()) {
            if (danger != null) {
                return;
            }
            if (cable(at) != null) {
                net(at);
            } else {
                touching(at);
            }
        }
    }

    @Nullable
    private BlockEntity model(BlockPos at, Planned planned) {
        boolean up = planned.settings.values().getOrDefault(MachineSettings.UP, 0L) == 1;
        return models.computeIfAbsent(new Model(planned.state, up), key -> {
            BlockEntity block = planned.state.getBlock() instanceof EntityBlock maker ? maker.newBlockEntity(at, planned.state) : null;
            if (block instanceof TransformerMachine transformer) {
                transformer.updateEnergyContainer(up);
            }
            return block;
        });
    }

    @Nullable
    private Cable cable(BlockPos at) {
        Planned planned = plan.get(at);
        int open = 0;
        if (planned != null) {
            if (!(planned.state.getBlock() instanceof CableBlock)) {
                return null;
            }
            open = ConfigHolder.INSTANCE.machines.gt6StylePipesCables ? planned.settings.open() : 63;
        }
        BlockEntity block = planned != null && !built ? model(at, planned) : level.isLoaded(at) ? level.getBlockEntity(at) : null;
        if (!(block instanceof CableBlockEntity cable)) {
            return null;
        }
        return new Cable(planned != null && !built ? open : open | cable.getConnections(), cable.getNodeData().getVoltage(),
                cable.getNodeData().getAmperage());
    }

    @Nullable
    private IEnergyContainer container(BlockPos at, Direction side) {
        Planned planned = plan.get(at);
        if (planned != null && !built) {
            return model(at, planned) instanceof MetaMachine machine ? machine.getTrait(NotifiableEnergyContainer.class) : null;
        }
        return level.isLoaded(at) && !(level.getBlockEntity(at) instanceof CableBlockEntity) ? GTCapabilityHelper.getEnergyContainer(level, at, side) : null;
    }

    private static boolean open(Cable cable, Direction side) {
        return (cable.open & 1 << side.ordinal()) != 0;
    }

    private static boolean explodes(IEnergyContainer container) {
        return container instanceof NotifiableEnergyContainer its && its.getMachine().getTrait(EnvironmentalExplosionTrait.class) != null;
    }

    /** A planned machine against what stands wall to wall with it. */
    private void touching(BlockPos at) {
        for (Direction side : GTUtil.DIRECTIONS) {
            BlockPos next = at.relative(side);
            IEnergyContainer here = container(at, side);
            if (here == null) {
                continue;
            }
            Cable cable = cable(next);
            if (cable != null) {
                // Live the moment the machine is there.
                if (!plan.containsKey(next) && open(cable, side.getOpposite())) {
                    net(next);
                }
                continue;
            }
            IEnergyContainer there = container(next, side.getOpposite());
            if (there != null) {
                feeds(here, side, there, next);
                feeds(there, side.getOpposite(), here, at);
            }
        }
    }

    private void feeds(IEnergyContainer from, Direction side, IEnergyContainer to, BlockPos at) {
        if (from.outputsEnergy(side) && to.inputsEnergy(side.getOpposite()) && explodes(to) && from.getOutputVoltage() > to.getInputVoltage()) {
            danger = overload(at, from.getOutputVoltage(), to.getInputVoltage());
        }
    }

    private static String overload(BlockPos at, long volts, long most) {
        return "machine at " + at.toShortString() + " would explode: " + volts + " V, takes " + most + " V";
    }

    private void net(BlockPos from) {
        if (seen.containsKey(from)) {
            return;
        }
        Map<BlockPos, Integer> index = new HashMap<>();
        List<BlockPos> where = new ArrayList<>();
        List<Cable> cables = new ArrayList<>();
        List<int[]> links = new ArrayList<>();
        List<Source> sources = new ArrayList<>();
        List<Sink> sinks = new ArrayList<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        index.put(from, 0);
        where.add(from);
        cables.add(cable(from));
        links.add(null);
        todo.add(from);
        while (!todo.isEmpty() && where.size() < CABLES) {
            BlockPos at = todo.remove();
            int me = index.get(at);
            Cable cable = cables.get(me);
            int[] next = new int[6];
            Arrays.fill(next, -1);
            for (Direction side : GTUtil.DIRECTIONS) {
                BlockPos there = at.relative(side);
                Cable other = cable(there);
                if (other != null) {
                    boolean mine = open(cable, side), its = open(other, side.getOpposite());
                    // A planned end opens the one it meets.
                    if (mine && its || mine && plan.containsKey(at) || its && plan.containsKey(there)) {
                        Integer known = index.get(there);
                        if (known == null) {
                            known = where.size();
                            index.put(there, known);
                            where.add(there);
                            cables.add(other);
                            links.add(null);
                            todo.add(there);
                        }
                        next[side.ordinal()] = known;
                    }
                } else if (open(cable, side)) {
                    IEnergyContainer machine = container(there, side.getOpposite());
                    if (machine != null) {
                        if (machine.outputsEnergy(side.getOpposite()) && machine.getOutputVoltage() > 0) {
                            sources.add(new Source(me, machine.getOutputVoltage(), machine.getOutputAmperage()));
                        }
                        if (machine.inputsEnergy(side.getOpposite())) {
                            sinks.add(new Sink(me, there, machine.getInputVoltage(), machine.getInputAmperage(), explodes(machine)));
                        }
                    }
                }
            }
            links.set(me, next);
        }
        seen.putAll(index);
        long volts = sources.stream().mapToLong(Source::volts).max().orElse(0);
        for (int i = 0; i < cables.size(); i++) {
            if (cables.get(i).volts < volts) {
                danger = "cable at " + where.get(i).toShortString() + " would burn: " + volts + " V, takes " + cables.get(i).volts + " V";
                return;
            }
        }
        for (Sink sink : sinks) {
            if (sink.explodes && sink.volts < volts) {
                danger = overload(sink.at, volts, sink.volts);
                return;
            }
        }
        if (warning == null && !sinks.isEmpty() && (long) sources.size() * cables.size() <= WALK) {
            amps(where, cables, links, sources, sinks);
        }
    }

    private void amps(List<BlockPos> where, List<Cable> cables, List<int[]> links, List<Source> sources, List<Sink> sinks) {
        int size = cables.size();
        long[] drawn = new long[size];
        sinks.forEach(sink -> drawn[sink.cable] += sink.amps);
        long[] supplied = new long[size];
        // Behind a cable, seen from each of its sides: two sources that come the same way share the machines beyond.
        long[] beyond = new long[size * 7];
        int[] order = new int[size];
        int[] parent = new int[size];
        int[] entered = new int[size];
        for (Source source : sources) {
            Arrays.fill(parent, -2);
            order[0] = source.cable;
            parent[source.cable] = -1;
            entered[source.cable] = 6;
            int count = 1;
            for (int i = 0; i < count; i++) {
                int[] next = links.get(order[i]);
                for (int side = 0; next != null && side < 6; side++) {
                    if (next[side] >= 0 && parent[next[side]] == -2) {
                        parent[next[side]] = order[i];
                        entered[next[side]] = side;
                        order[count++] = next[side];
                    }
                }
            }
            long[] through = drawn.clone();
            for (int i = count - 1; i >= 0; i--) {
                int at = order[i];
                if (parent[at] >= 0) {
                    through[parent[at]] += through[at];
                }
                supplied[at] += Math.min(source.amps, through[at]);
                int slot = at * 7 + entered[at];
                beyond[slot] = Math.max(beyond[slot], through[at]);
            }
        }
        for (int i = 0; i < size; i++) {
            long wanted = 0;
            for (int side = 0; side < 7; side++) {
                wanted += beyond[i * 7 + side];
            }
            long load = Math.min(supplied[i], wanted);
            if (load > cables.get(i).amps) {
                warning = "cable at " + where.get(i).toShortString() + " may burn at full load: " + load + " A, takes " + cables.get(i).amps + " A";
                return;
            }
        }
    }
}
