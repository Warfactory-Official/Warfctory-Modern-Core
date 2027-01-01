package com.norwood.wfcore.sensor;

import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.sensor.client.MotorLoop;
import com.wf.wflib.recon.api.Band;
import com.wf.wflib.recon.api.SensorSpec;

public class RadarStationMachine extends ContactStationMachine {

    /** Front to back, then up, then along the front's clockwise. */
    public static final String[][] SLICES = {
            { "BBBBBBBBB", "         ", "         ", "         ", "AAAAAAAAA", "         ",
                    "         ", "         ", "         ", "         ", "         " },
            { "BBBBBBBBB", " FAAKKKF ", " FAASKKF ", " FGGGGGF ", "AAAAAAAAA", "         ",
                    "         ", "         ", "         ", "         ", "         " },
            { "BBBBBBBBB", " K     K ", " K     K ", " G     G ", "AAAAAAAAA", "  F   F  ",
                    "  F   F  ", "  FFFFF  ", "  F   F  ", "  F   F  ", "  GGGGG  " },
            { "BBBBBBBBB", " K     K ", " K     K ", " G     G ", "AAAAAAAAA", "         ",
                    "         ", "  F   F  ", "         ", "         ", "  GGGGG  " },
            { "BBBBBBBBB", " K  C  K ", " K  C  K ", " G  C  G ", "AAAACAAAA", "    C    ",
                    "    C    ", "  F C F  ", "    C    ", "    C    ", "  GGGGG  " },
            { "BBBBBBBBB", " K     K ", " K     K ", " G     G ", "AAAAAAAAA", "         ",
                    "         ", "  F   F  ", "         ", "         ", "  GGGGG  " },
            { "BBBBBBBBB", " K     K ", " K     K ", " G     G ", "AAAAAAAAA", "  F   F  ",
                    "  F   F  ", "  FFFFF  ", "  F   F  ", "  F   F  ", "  GGGGG  " },
            { "BBBBBBBBB", " FKKKKKF ", " FKKKKKF ", " FGGGGGF ", "AAAAAAAAA", "         ",
                    "         ", "         ", "         ", "         ", "         " },
            { "BBBBBBBBB", "         ", "         ", "         ", "AAAAAAAAA", "         ",
                    "         ", "         ", "         ", "         ", "         " },
    };
    /** Place of the controller. */
    public static final int COLUMN = 4, LAYER = 2;

    private static final double MAST = 14;
    private static final int START = 200, SWEEP = 20;

    private float turned, rate;
    private double turnedAt;

    public RadarStationMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    @Override
    public String kind() {
        return "radar";
    }

    @Override
    protected SensorSpec spec(long netId) {
        return SensorSpec.surveillanceRadar(netId, SensorConfig.RADAR.sight().get()).withMast(MAST).withSweep(SWEEP);
    }

    @Override
    public long getDraw() {
        return GTValues.VA[GTValues.MV];
    }

    @Override
    public int getStartTicks() {
        return START;
    }

    @Override
    protected double linkRange() {
        return SensorConfig.RADAR.link().get();
    }

    @Override
    protected double linkMast() {
        return MAST;
    }

    @Override
    protected Band band() {
        return Band.RADAR;
    }

    @Override
    protected double reach() {
        return getRange();
    }

    @Override
    protected double eyeHeight() {
        return MAST;
    }

    @Override
    protected int most() {
        return 24;
    }

    //////////////////// head, client ////////////////////

    /** Degrees a tick; share of it gained a tick. */
    private static final float TURN = 4.5F, SPIN_UP = 0.008F;
    private static final int LONGEST = 20;

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        turn(getLevel().getGameTime());
        MotorLoop.keep(this, WFSounds.SENSOR_RADAR_MOTOR.get(), 9, 3, 1, () -> rate);
    }

    /** Turns the head on to {@code now}. @return degrees clockwise from the front */
    public float turn(double now) {
        float passed = (float) Math.clamp(now - turnedAt, 0, LONGEST);
        turnedAt = Math.max(turnedAt, now);
        rate = Mth.approach(rate, getStatus().runs() ? 1 : 0, SPIN_UP * passed);
        turned = (turned + rate * TURN * passed) % 360;
        return turned;
    }
}
