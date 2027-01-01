package com.norwood.wfcore.sensor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.norwood.wfcore.common.sound.WFSounds;
import com.wf.wflib.recon.api.Band;
import com.wf.wflib.recon.api.SensorSpec;

public class SonarStationMachine extends ContactStationMachine {

    /** Front to back, then up, then along the front's clockwise. */
    public static final String[][] SLICES = {
            { "BBBBBBB", "AAAKKKA", "FAAS  F", "F     F",
                    "F     F", "F     F", "F     F", "AFFFFFA" },
            { "BBBBBBB", "  AAA  ", "  www  ", "  www  ",
                    "  www  ", "  www  ", "  www  ", "F  F  F" },
            { "BBBBBBB", "  TTT  ", " wwwww ", " wwwww ",
                    " wwwww ", " wwwww ", " wwwww ", "F  F  F" },
            { "BBBBBBB", "  TTT  ", " wwwww ", " wwwww ",
                    " wwwww ", " wwwww ", " wwwww ", "F  T  F" },
            { "BBBBBBB", "  TTT  ", " wwwww ", " wwwww ",
                    " wwwww ", " wwwww ", " wwwww ", "F  F  F" },
            { "BBBBBBB", "  ACA  ", "  www  ", "  www  ",
                    "  www  ", "  www  ", "  www  ", "F  F  F" },
            { "BBBBBBB", "A     A", "F     F", "F     F",
                    "F     F", "F     F", "F     F", "AFFFFFA" },
    };
    /** Place of the controller. */
    public static final int COLUMN = 3, LAYER = 2;
    /** Ticks from one ping to the next. */
    public static final int PING = 40;

    private static final double LOUDEST = 2, MAST = 4;
    private static final int OWN_PING = 8;
    private static final int START = 1200, PING_DRAW = 12;
    /** Ticks of pinging in store before it starts. */
    private static final int RESERVE = 10;
    private static final int LISTEN_FOR_SIGNAL = 5, WATER_CHECK = 20;
    /** Layers of the drum. */
    private static final int BOTTOM = 2, TOP = 5;

    /** Game time of the first ping; 0 = only listening. */
    @SyncToClient
    private long pingingSince;
    private int waterCheck;
    private boolean wet;

    public SonarStationMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    @Override
    public String kind() {
        return "sonar";
    }

    @Override
    public String activity() {
        return isPinging() ? "pinging" : super.activity();
    }

    @Override
    protected SensorSpec spec(long netId) {
        SensorSpec listening = SensorSpec.sonarArray(netId, SensorConfig.SONAR.sight().get());
        return isPinging() ? listening.withRadiating(true).withSweep(PING) : listening;
    }

    @Override
    public long getDraw() {
        return isPinging() ? super.getDraw() * PING_DRAW : super.getDraw();
    }

    @Override
    public int getStartTicks() {
        return START;
    }

    @Override
    protected double linkRange() {
        return SensorConfig.SONAR.link().get();
    }

    @Override
    protected double linkMast() {
        return MAST;
    }

    @Override
    protected Band band() {
        return Band.SONAR;
    }

    @Override
    protected double reach() {
        return getRange() * LOUDEST;
    }

    /** Other sets of the net hear this one ping. */
    @Override
    protected boolean shows(int contact) {
        return super.shows(contact) && !(friendly(contact) && distance(contact) <= OWN_PING);
    }

    //////////////////// water ////////////////////

    @Override
    protected boolean isWet(ServerLevel level) {
        if (--waterCheck <= 0) {
            waterCheck = WATER_CHECK;
            wet = isDrumUnderWater(level);
        }
        return wet;
    }

    private boolean isDrumUnderWater(ServerLevel level) {
        Direction front = getFrontFacing();
        for (int slice = 0; slice < SLICES.length; slice++) {
            for (int layer = BOTTOM; layer <= TOP; layer++) {
                String row = SLICES[slice][layer];
                for (int column = 0; column < row.length(); column++) {
                    if (row.charAt(column) != 'w') {
                        continue;
                    }
                    BlockPos pos = getBlockPos().relative(front.getClockWise(), column - COLUMN).above(layer - LAYER)
                            .relative(front.getOpposite(), slice);
                    if (!level.getFluidState(pos).is(FluidTags.WATER)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    //////////////////// ping ////////////////////

    public boolean isPinging() {
        return pingingSince != 0;
    }

    /** Ticks since the last ping. */
    public float getPingAge(float partialTick) {
        return Math.floorMod(getLevel().getGameTime() - pingingSince, PING) + partialTick;
    }

    @Override
    protected void tickOnline(ServerLevel level) {
        super.tickOnline(level);
        long now = level.getGameTime();
        long ping = super.getDraw() * PING_DRAW;
        if (isPinging()) {
            if (getStoredEnergy() < ping || (now - pingingSince) % PING == 0 && !isSignalled(level)) {
                setPingingSince(0);
            }
        } else if (now % LISTEN_FOR_SIGNAL == 0 && getStoredEnergy() >= ping * RESERVE && isSignalled(level)) {
            setPingingSince(now);
        }
        if (isPinging() && (now - pingingSince) % PING == 0) {
            level.playSound(null, getBlockPos().relative(getFrontFacing().getOpposite(), 3), WFSounds.SENSOR_PING.get(), SoundSource.BLOCKS, 2, 1);
        }
    }

    @Override
    protected void tickBlind() {
        super.tickBlind();
        if (isPinging()) {
            setPingingSince(0);
        }
    }

    private boolean isSignalled(ServerLevel level) {
        return level.hasNeighborSignal(getBlockPos()) ||
                getParts().stream().anyMatch(part -> level.hasNeighborSignal(part.getBlockPos()));
    }

    private void setPingingSince(long time) {
        pingingSince = time;
        syncDataHolder.markClientSyncFieldDirty("pingingSince");
    }
}
