package com.norwood.wfcore.common.pipenet.ac.net;

import com.gregtechceu.gtceu.api.pipenet.PipeNet;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import com.norwood.wfcore.common.pipenet.ac.ACPipeProperties;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ACPipeNet extends PipeNet<ACPipeProperties> {

    // invalidated by replacement: a walk that began before the clear writes into the dead map
    private volatile Map<BlockPos, List<ACRoutePath>> netData = new ConcurrentHashMap<>();

    public ACPipeNet(LevelACPipeNet world) {
        super(world);
    }

    /** Routes from {@code pipePos}, nearest first. */
    public List<ACRoutePath> getNetData(BlockPos pipePos) {
        Map<BlockPos, List<ACRoutePath>> cache = netData;
        List<ACRoutePath> data = cache.get(pipePos);
        if (data == null) {
            data = ACPipeWalker.createNetData(this, pipePos);
            if (data == null) return List.of();
            data.sort(Comparator.comparingInt(ACRoutePath::getDistance));
            cache.put(pipePos, data);
        }
        return data;
    }

    @Override
    public void onNeighbourUpdate(BlockPos fromPos) {
        netData = new ConcurrentHashMap<>();
    }

    @Override
    public void onPipeConnectionsUpdate() {
        netData = new ConcurrentHashMap<>();
    }

    @Override
    protected void writeNodeData(ACPipeProperties nodeData, CompoundTag tagCompound) {
        tagCompound.putLong("throughput", nodeData.throughput);
    }

    @Override
    protected ACPipeProperties readNodeData(CompoundTag tagCompound) {
        return new ACPipeProperties(tagCompound.getLong("throughput"));
    }
}
