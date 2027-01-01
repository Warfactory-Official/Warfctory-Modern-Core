package com.norwood.wfcore.sensor;

import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.sensor.client.MotorLoop;
import com.wf.wflib.recon.api.Band;
import com.wf.wflib.recon.api.SensorSpec;

public class ThermalStationMachine extends ContactStationMachine {

    /** Front to back, then up, then along the front's clockwise. */
    public static final String[][] SLICES = {
            { "BBBBB", "HHKKH", "HHSKH", "A   A", "     ", "     ", "     ",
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

    private static final double HOTTEST = 1.5, EYES = 10;
    private static final int START = 300;

    private float yaw, pitch;
    private float heardYaw, heardPitch, turning;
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
        return SensorSpec.thermalImager(netId, SensorConfig.THERMAL.sight().get()).withMast(EYES);
    }

    @Override
    public int getStartTicks() {
        return START;
    }

    @Override
    protected double linkRange() {
        return SensorConfig.THERMAL.link().get();
    }

    @Override
    protected double linkMast() {
        return EYES;
    }

    @Override
    protected Band band() {
        return Band.THERMAL;
    }

    @Override
    protected double reach() {
        return getRange() * HOTTEST;
    }

    @Override
    protected double eyeHeight() {
        return EYES;
    }

    //////////////////// head, client ////////////////////

    private static final float TURN = 2.5F, TILT = 1.2F, SWEEP = 160, STEEPEST = 35;
    private static final int SWEEP_TICKS = 720, FORGET = 100;
    /** Fastest of a sweep, degrees a tick. */
    private static final float SWEEP_RATE = (float) (SWEEP * 2 * Math.PI / SWEEP_TICKS);

    /** Turns the head on to {@code now}: after the nearest contact, else sweeping. */
    public void aim(double now) {
        float step = (float) Math.clamp(now - aimedAt, 0, FORGET);
        aimedAt = Math.max(aimedAt, now);
        if (!getStatus().runs()) {
            return;
        }
        float toYaw, toPitch = 0;
        int[] contacts = getContacts();
        if (contacts.length > 0) {
            toYaw = bearing(contacts[0]) - 180 - getFrontFacing().toYRot();
            toPitch = Math.clamp(elevation(contacts[0]), -STEEPEST, STEEPEST);
        } else {
            toYaw = SWEEP * Mth.sin((float) (now % SWEEP_TICKS / SWEEP_TICKS * 2 * Math.PI));
        }
        yaw = Mth.approachDegrees(yaw, toYaw, TURN * step);
        pitch = Mth.approach(pitch, toPitch, TILT * step);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        aim(getLevel().getGameTime());
        turning = Math.min(1, (Mth.degreesDifferenceAbs(heardYaw, yaw) + Math.abs(pitch - heardPitch)) / SWEEP_RATE);
        heardYaw = yaw;
        heardPitch = pitch;
        MotorLoop.keep(this, WFSounds.SENSOR_HEAD_MOTOR.get(), 10, 2, 1, () -> turning);
    }

    /** Degrees clockwise from the front. */
    public float getYaw() {
        return yaw;
    }

    public float getPitch() {
        return pitch;
    }
}
