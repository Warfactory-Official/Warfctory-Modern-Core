package com.norwood.wfcore.sensor;

import java.util.Arrays;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.wf.wflib.recon.api.Band;
import com.wf.wflib.recon.api.IffState;
import com.wf.wflib.recon.api.ReconNet;
import com.wf.wflib.recon.api.SensorSpec;
import com.wf.wflib.recon.api.Track;

public class ThermalStationMachine extends SensorStationMachine {

    /** Front to back, then up, then along the front's clockwise. */
    public static final String[][] SLICES = {
            { "BBBBB", "FKKKF", "FKSKF", "A   A", "     ", "     ", "     ",
                    "     ", "     ", "     ", "     ", "aaaaa", "aaaaa", "aaaaa" },
            { "BBBBB", "KHHHK", "KHHHK", " FFF ", " F F ", " F F ", " FFF ",
                    " F F ", " F F ", " F F ", " HHH ", "aaaaa", "aaaaa", "aaaaa" },
            { "BBBBB", "KHHHK", "KHHHK", " FCF ", "  C  ", "  C  ", " FCF ",
                    "  C  ", "  C  ", "  C  ", " HHH ", "aaaaa", "aaaaa", "aaaaa" },
            { "BBBBB", "KHHHK", "KHHHK", " FFF ", " F F ", " F F ", " FFF ",
                    " F F ", " F F ", " F F ", " HHH ", "aaaaa", "aaaaa", "aaaaa" },
            { "BBBBB", "FKKKF", "FKKKF", "A   A", "     ", "     ", "     ",
                    "     ", "     ", "     ", "     ", "aaaaa", "aaaaa", "aaaaa" },
    };
    /** Place of the controller. */
    public static final int COLUMN = 2, LAYER = 2;

    private static final double RANGE = 96, HOTTEST = 1.5, EYES = 10, LINK = 112;
    private static final int START = 300;
    private static final int LOOK = 10, STALE = 60, MOST = 8;

    /** Nearest first, see {@link #bearing}. */
    @SyncToClient
    private int[] contacts = {};

    private float yaw, pitch;
    private double aimedAt;

    public ThermalStationMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    @Override
    public String kind() {
        return "thermal";
    }

    @Override
    protected SensorSpec spec(long netId) {
        return SensorSpec.thermalImager(netId, RANGE).withMast(EYES);
    }

    @Override
    public int getStartTicks() {
        return START;
    }

    @Override
    protected double linkRange() {
        return LINK;
    }

    @Override
    protected double linkMast() {
        return EYES;
    }

    //////////////////// contacts ////////////////////

    public int[] getContacts() {
        return contacts;
    }

    /** Degrees, 0 = north, clockwise. */
    public static int bearing(int contact) {
        return contact & 0x1FF;
    }

    public static int distance(int contact) {
        return contact >> 9 & 0x3FF;
    }

    /** Degrees above the horizon. */
    public static int elevation(int contact) {
        return (contact >> 19 & 0xFF) - 90;
    }

    public static boolean friendly(int contact) {
        return contact >> 27 != 0;
    }

    private int pack(Track track, long now) {
        BlockPos pos = getBlockPos();
        double dx = track.predictedX(now) - pos.getX() - 0.5, dz = track.predictedZ(now) - pos.getZ() - 0.5;
        double dy = track.predictedY(now) - pos.getY() - 0.5 - EYES, flat = Math.sqrt(dx * dx + dz * dz);
        int bearing = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(dx, -dz))), 360);
        int elevation = (int) Math.round(Math.toDegrees(Math.atan2(dy, flat)));
        int distance = Math.min(0x3FF, (int) Math.sqrt(flat * flat + dy * dy));
        return bearing | distance << 9 | elevation + 90 << 19 | (track.iff() == IffState.FRIENDLY ? 1 << 27 : 0);
    }

    @Override
    protected void tickOnline(ServerLevel level) {
        long now = level.getGameTime();
        if (now % LOOK != 0) {
            return;
        }
        List<Track> tracks = ReconNet.picture(level, netId()).tracks();
        show(tracks.stream()
                .filter(track -> (track.bandMask() & 1 << Band.THERMAL.ordinal()) != 0 && now - track.lastSeenTick() <= STALE)
                .map(track -> pack(track, now))
                .filter(contact -> distance(contact) <= RANGE * HOTTEST)
                .sorted((a, b) -> distance(a) - distance(b))
                .limit(MOST).mapToInt(Integer::intValue).toArray());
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

    //////////////////// head, client ////////////////////

    private static final float TURN = 2.5F, TILT = 1.2F, SWEEP = 160, STEEPEST = 35;
    private static final int SWEEP_TICKS = 720, FORGET = 100;

    /** Turns the head on to {@code now}: after the nearest contact, else sweeping. */
    public void aim(double now) {
        float step = (float) Math.clamp(now - aimedAt, 0, FORGET);
        aimedAt = now;
        if (!getStatus().runs()) {
            return;
        }
        float toYaw, toPitch = 0;
        if (contacts.length > 0) {
            toYaw = bearing(contacts[0]) - 180 - getFrontFacing().toYRot();
            toPitch = Math.clamp(elevation(contacts[0]), -STEEPEST, STEEPEST);
        } else {
            toYaw = SWEEP * Mth.sin((float) (now % SWEEP_TICKS / SWEEP_TICKS * 2 * Math.PI));
        }
        yaw = Mth.approachDegrees(yaw, toYaw, TURN * step);
        pitch = Mth.approach(pitch, toPitch, TILT * step);
    }

    /** Degrees clockwise from the front. */
    public float getYaw() {
        return yaw;
    }

    public float getPitch() {
        return pitch;
    }
}
