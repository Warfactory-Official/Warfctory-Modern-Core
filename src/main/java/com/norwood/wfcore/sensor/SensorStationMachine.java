package com.norwood.wfcore.sensor;

import net.minecraft.server.level.ServerLevel;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.wf.wflib.core.api.ChunkTicketOps;
import com.wf.wflib.recon.api.ReconNet;
import com.wf.wflib.recon.api.SensorHandle;
import com.wf.wflib.recon.api.SensorSpec;

import org.jetbrains.annotations.Nullable;

/** A multiblock sensor on the wflib recon grid. */
public abstract class SensorStationMachine extends GridStationMachine {

    @Nullable
    private volatile SensorHandle sensor;

    protected SensorStationMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    protected abstract SensorSpec spec(long netId);

    @Override
    public final double getRange() {
        return spec(netId()).baseRange();
    }

    @Override
    protected void work(ServerLevel level) {
        SensorHandle held = ReconNet.touchSensor(level, sensor, getBlockPos(), spec(netId()));
        if (held != null) {
            sensor = held;
        } else {
            ChunkTicketOps.run(level, this::enlist);
        }
        super.work(level);
    }

    @Override
    protected void rest(ServerLevel level) {
        super.rest(level);
        if (sensor != null) {
            sensor = null;
            ReconNet.unregisterSensor(level, getBlockPos(), netId());
        }
    }

    private void enlist() {
        if (!isRemoved() && getStatus() == Status.ONLINE && getLevel() instanceof ServerLevel level) {
            sensor = ReconNet.registerSensor(level, getBlockPos(), spec(netId()));
        }
    }

    @Override
    protected void leave(ServerLevel level) {
        super.leave(level);
        sensor = null;
        ReconNet.unregisterSensor(level, getBlockPos(), netId());
    }
}
