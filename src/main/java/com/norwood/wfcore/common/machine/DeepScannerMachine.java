package com.norwood.wfcore.common.machine;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;

import com.norwood.wfcore.radar.RadarProfile;

/** Pounds the ground with a drop weight and listens. */
public class DeepScannerMachine extends RadarMachine {

    /** Front to back, then up, then along the front's clockwise. */
    public static final String[][] SLICES = {
            { "BBBBBBB", "  KKK  ", "  KAK  ", "       ", "       ", "       ",
                    "       ", "       ", "       ", "       ", "       " },
            { "BBBBBBB", " C   C ", " C   C ", " C   C ", " C   C ", " CCCCC ",
                    " C   C ", " C   C ", " C   C ", " CCCCC ", " DDDDD " },
            { "BBEEEBB", "  aaa  ", "  aaa  ", "  aaa  ", "  aaa  ", " CaaaC ",
                    "  aaa  ", "  aaa  ", "  aaa  ", " CaaaC ", " DDDDD " },
            { "BBEEEBB", "  aaa  ", "  aaa  ", "  aaa  ", "  aaa  ", " CaaaC ",
                    "  aaa  ", "  aaa  ", "  aaa  ", " CaaaC ", " DDaDD " },
            { "BBEEEBB", "  aaa  ", "  aaa  ", "  aaa  ", "  aaa  ", " CaaaC ",
                    "  aaa  ", "  aaa  ", "  aaa  ", " CaaaC ", " DDDDD " },
            { "BBBBBBB", " C   C ", " C   C ", " C   C ", " C   C ", " CCCCC ",
                    " C   C ", " C   C ", " C   C ", " CCCCC ", " DDDDD " },
            { "BBBBBBB", "       ", "       ", "       ", "       ", "       ",
                    "       ", "       ", "       ", "       ", "       " },
    };
    /** Place of the controller. */
    public static final int COLUMN = 3, LAYER = 2;

    /** Ticks of one blow. */
    private static final int RISE = 110, HANG = 8, DROP = 9, BLOW = 160;
    private static final float LOWERED = 0.006F;

    private float raised, phase;
    private double liftedAt;
    private boolean struck;

    public DeepScannerMachine(BlockEntityCreationInfo info) {
        super(info, RadarProfile.SEISMIC);
    }

    /** Client: moves the weight on to {@code now}; 0 = on the anvil, 1 = at the top. */
    public float lift(double now) {
        float passed = (float) Math.clamp(now - liftedAt, 0, 20);
        liftedAt = now;
        if (!isScanning()) {
            phase = 0;
            raised = Math.max(0, raised - LOWERED * passed);
        } else if (isAnimAdvancing() && (phase > 0 || raised == 0)) {
            float before = phase;
            phase += passed;
            struck |= before < RISE + HANG + DROP && phase >= RISE + HANG + DROP;
            phase %= BLOW;
            float fall = (phase - RISE - HANG) / DROP;
            raised = phase < RISE ? phase / RISE : fall <= 0 ? 1 : Math.max(0, 1 - fall * fall);
        } else if (isAnimAdvancing()) {
            raised = Math.max(0, raised - LOWERED * passed);
        }
        return raised;
    }

    /** Client: true once after each blow. */
    public boolean takeStrike() {
        boolean was = struck;
        struck = false;
        return was;
    }

    /** Client: ticks since the last blow. */
    public float sinceBlow() {
        return (phase + BLOW - RISE - HANG - DROP) % BLOW;
    }
}
