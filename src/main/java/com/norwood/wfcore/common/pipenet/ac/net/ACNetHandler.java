package com.norwood.wfcore.common.pipenet.ac.net;

import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import com.norwood.wfcore.api.capability.IACEnergyContainer;
import com.norwood.wfcore.common.pipenet.ac.ACPipeBlockEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Per-side AC capability of a cable: pushes to every reachable AC input, nearest first. */
public class ACNetHandler implements IACEnergyContainer {

    private static final ThreadLocal<List<ACPipeNet>> TRANSFERRING = ThreadLocal.withInitial(ArrayList::new);

    private ACPipeNet net;
    private final ACPipeBlockEntity pipe;
    private final Direction facing;
    private final Level world;

    public ACNetHandler(ACPipeNet net, @NotNull ACPipeBlockEntity pipe, @Nullable Direction facing) {
        this.net = net;
        this.pipe = pipe;
        this.facing = facing;
        this.world = pipe.getLevel();
    }

    public void updateNetwork(ACPipeNet net) {
        this.net = net;
    }

    public ACPipeNet getNet() {
        return net;
    }

    private boolean live() {
        return net != null && !pipe.isRemoved() && !(facing != null && pipe.isBlocked(facing));
    }

    private void setPipesActive(ACRoutePath route) {
        for (ACPipeBlockEntity p : route.getPath()) p.setActive(true, 100);
    }

    @Override
    public long acceptEnergy(Direction side, long amount, boolean simulate) {
        if (!live() || amount <= 0) return 0;
        List<ACPipeNet> active = TRANSFERRING.get();
        if (active.contains(net)) return 0;
        active.add(net);
        try {
            long moved = 0;
            for (ACRoutePath route : net.getNetData(pipe.getBlockPos())) {
                if (pipe.getBlockPos().equals(route.getTargetPipePos()) && side == route.getTargetFacing()) continue;
                IACEnergyContainer dest = route.getHandler(world);
                Direction in = route.getTargetFacing().getOpposite();
                if (dest == null || !dest.inputsAC(in)) continue;
                long want = Math.min(amount - moved, route.getMinThroughput());
                for (ACPipeBlockEntity p : route.getPath()) want = Math.min(want, p.acHeadroom(world));
                if (want <= 0) continue;
                long took = dest.acceptEnergy(in, want, simulate);
                if (took <= 0) continue;
                if (!simulate) {
                    for (ACPipeBlockEntity p : route.getPath()) p.acUse(world, took);
                    setPipesActive(route);
                }
                moved += took;
                if (moved >= amount) break;
            }
            return moved;
        } finally {
            active.remove(active.size() - 1);
        }
    }

    @Override
    public boolean hasDestination(Direction side) {
        if (!live()) return false;
        for (ACRoutePath route : net.getNetData(pipe.getBlockPos())) {
            if (pipe.getBlockPos().equals(route.getTargetPipePos()) && side == route.getTargetFacing()) continue;
            IACEnergyContainer dest = route.getHandler(world);
            if (dest != null && dest.inputsAC(route.getTargetFacing().getOpposite())) return true;
        }
        return false;
    }

    @Override
    public long getThroughput() {
        return pipe.getNodeData().throughput;
    }

    @Override
    public boolean inputsAC(Direction side) {
        return true;
    }

    @Override
    public boolean outputsAC(Direction side) {
        return true;
    }
}
