package com.norwood.wfcore.sensor;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.sensor.client.MotorLoop;
import com.wf.wflib.recon.api.Band;
import com.wf.wflib.recon.api.ReconNet;
import com.wf.wflib.recon.api.SeismicFix;
import com.wf.wflib.recon.api.SensorSpec;

public class SeismicStationMachine extends SensorStationMachine {

    /** Along the front's clockwise, then up from the foot of the shaft, then front to back. */
    public static final String[][] SLICES = {
            { "       ", "       ", "       ", "       ", "       ", "       ",
                    "BBBBBBB", "aaaAAAF", "aaaSAAF", "    FaF", "    FaF", "    FaF", "    AFA" },
            { "     P ", "     P ", "     P ", "     P ", "     P ", "     P ",
                    "BBBBBPB", "aaaaaaa", "aaaaaaa", "    aaa", "    aaa", "    aaa", "    AaA" },
            { "       ", "       ", "       ", "       ", "       ", "       ",
                    "BBBBBBB", "KKKKFaF", "CA  FaF", "    FaF", "    FaF", "    FaF", "    AAA" },
    };
    /** Place of the controller. */
    public static final int COLUMN = 3, LAYER = 8;

    private static final double MAST = 4;
    /** Of {@link #START}. */
    private static final int LOWERING = 300, GRIPPING = 40;
    private static final int START = 1200;

    /** Game time; 0 = nothing yet. */
    @SyncToClient
    private long heardAt;
    @SyncToClient
    private float heardPower;
    @SyncToClient
    private int heardDistance;
    private long stamp = -1;
    private float winding;

    public SeismicStationMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    @Override
    public String kind() {
        return "seismic";
    }

    @Override
    protected SensorSpec spec(long netId) {
        return SensorSpec.seismicArray(netId, SensorConfig.SEISMIC.sight().get());
    }

    @Override
    public int getStartTicks() {
        return START;
    }

    @Override
    protected double linkRange() {
        return SensorConfig.SEISMIC.link().get();
    }

    @Override
    protected double linkMast() {
        return MAST;
    }

    /** 0 = in the tower, 1 = down the shaft. */
    public float getDepth(float partialTick) {
        float t = Math.min(1, getProgress(partialTick) / LOWERING);
        return t * t * (3 - 2 * t);
    }

    /** 0 = arms folded, 1 = against the pipe. */
    public float getGrip(float partialTick) {
        return Math.clamp((getProgress(partialTick) - LOWERING) / GRIPPING, 0, 1);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        float at = getProgress(0);
        winding = at > 0 && at < LOWERING ? 1 : 0;
        MotorLoop.keep(this, WFSounds.SENSOR_WINCH.get(), 0, 0, 1, () -> winding);
    }

    public long getHeardAt() {
        return heardAt;
    }

    public float getHeardPower() {
        return heardPower;
    }

    public int getHeardDistance() {
        return heardDistance;
    }

    @Override
    protected void tickOnline(ServerLevel level) {
        long now = ReconNet.eventStamp(level, netId());
        if (now == stamp) {
            return;
        }
        boolean first = stamp < 0;
        stamp = now;
        if (first) {
            return;
        }
        SeismicFix last = null;
        for (SeismicFix fix : ReconNet.events(level, netId())) {
            last = fix.band() == Band.SEISMIC ? fix : last;
        }
        if (last != null) {
            heardAt = level.getGameTime();
            heardPower = (float) last.power();
            heardDistance = (int) Math.sqrt(getBlockPos().distToCenterSqr(last.x(), last.y(), last.z()));
            syncDataHolder.markClientSyncFieldDirty("heardAt");
            syncDataHolder.markClientSyncFieldDirty("heardPower");
            syncDataHolder.markClientSyncFieldDirty("heardDistance");
        }
    }
}
