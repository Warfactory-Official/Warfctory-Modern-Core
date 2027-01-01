package com.norwood.wfcore.sensor;

import java.util.Arrays;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.wf.wflib.recon.api.Band;
import com.wf.wflib.recon.api.IffState;
import com.wf.wflib.recon.api.ReconNet;
import com.wf.wflib.recon.api.Track;

/** Shows what its net holds in one band. */
public abstract class ContactStationMachine extends SensorStationMachine {

    private static final int LOOK = 10, STALE = 60;

    /** Nearest first, see {@link #bearing}. */
    @SyncToClient
    private int[] contacts = {};

    protected ContactStationMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    protected abstract Band band();

    /** Contacts further away are left out. */
    protected abstract double reach();

    protected double eyeHeight() {
        return 0;
    }

    /** Contacts kept, the nearest. */
    protected int most() {
        return 8;
    }

    protected boolean shows(int contact) {
        return distance(contact) <= reach();
    }

    public final int[] getContacts() {
        return contacts;
    }

    /** Degrees, 0 = north, clockwise. */
    public static int bearing(int contact) {
        return contact & 0x1FF;
    }

    public static int distance(int contact) {
        return contact >> 9 & 0xFFF;
    }

    /** Degrees above the horizon. */
    public static int elevation(int contact) {
        return (contact >> 21 & 0xFF) - 90;
    }

    public static boolean friendly(int contact) {
        return contact >> 29 != 0;
    }

    private int pack(Track track, long now) {
        BlockPos pos = getBlockPos();
        double dx = track.predictedX(now) - pos.getX() - 0.5, dz = track.predictedZ(now) - pos.getZ() - 0.5;
        double dy = track.predictedY(now) - pos.getY() - 0.5 - eyeHeight(), flat = Math.sqrt(dx * dx + dz * dz);
        int bearing = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(dx, -dz))), 360);
        int elevation = (int) Math.round(Math.toDegrees(Math.atan2(dy, flat)));
        int distance = Math.min(0xFFF, (int) Math.sqrt(flat * flat + dy * dy));
        return bearing | distance << 9 | elevation + 90 << 21 | (track.iff() == IffState.FRIENDLY ? 1 << 29 : 0);
    }

    @Override
    protected void tickOnline(ServerLevel level) {
        long now = level.getGameTime();
        if (now % LOOK != 0) {
            return;
        }
        List<Track> tracks = ReconNet.picture(level, netId()).tracks();
        show(tracks.stream()
                .filter(track -> (track.bandMask() & 1 << band().ordinal()) != 0 && now - track.lastSeenTick() <= STALE)
                .map(track -> pack(track, now))
                .filter(this::shows)
                .sorted((a, b) -> distance(a) - distance(b))
                .limit(most()).mapToInt(Integer::intValue).toArray());
    }

    @Override
    protected void tickBlind() {
        show(new int[0]);
    }

    private void show(int[] seen) {
        if (!Arrays.equals(contacts, seen)) {
            contacts = seen;
            syncDataHolder.markClientSyncFieldDirty("contacts");
        }
    }
}
