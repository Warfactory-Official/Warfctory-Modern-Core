package com.norwood.wfcore.power.heat.client;

import net.minecraft.util.Mth;

/**
 * Pose of one side of the beam engine, in the plane of its rods; must match the measures of {@code small_stirling_kit.glb}.
 *
 * @param pinX     crank pin
 * @param crossRod angle of the rod from the pin to the plunger's crosshead at {@code crossX}
 * @param beamRod  angle of the rod from the pin up to the beam
 * @param link     angle of the link from the piston up to the beam
 */
record StirlingLinkage(float crank, float pinX, float pinY, float crossX, float crossRod, float beamRod, float beam, float pistonY, float link) {

    static final float WHEEL_X = 0.72F, WHEEL_Y = 1.78F, PIVOT_X = 0.02F, PIVOT_Y = 2.62F, PISTON_X = -0.68F;
    private static final float CRANK = 0.22F, CROSS_ROD = 0.85F, BEAM_ROD = 0.92F, LINK = 0.3F, ARM = 0.7F, RISE = 0.08F;

    static StirlingLinkage at(float crank) {
        float pinX = WHEEL_X + CRANK * Mth.cos(crank), pinY = WHEEL_Y + CRANK * Mth.sin(crank);
        float crossX = pinX - Mth.sqrt(Mth.square(CROSS_ROD) - Mth.square(pinY - WHEEL_Y));
        float reach = Mth.sqrt(Mth.square(ARM) + Mth.square(RISE)), tilt = (float) Math.atan2(RISE, ARM);
        float dx = pinX - PIVOT_X, dy = pinY - PIVOT_Y, away = Mth.sqrt(dx * dx + dy * dy);
        float end = (float) (Math.atan2(dy, dx) + Math.acos((reach * reach + away * away - BEAM_ROD * BEAM_ROD) / (2 * reach * away)));
        float beam = end - tilt, far = beam + Mth.PI - tilt;
        float headX = PIVOT_X + reach * Mth.cos(end), headY = PIVOT_Y + reach * Mth.sin(end), tailX = PIVOT_X + reach * Mth.cos(far), tailY = PIVOT_Y + reach * Mth.sin(far);
        float pistonY = tailY - Mth.sqrt(LINK * LINK - Mth.square(tailX - PISTON_X));
        return new StirlingLinkage(crank, pinX, pinY, crossX, (float) Math.atan2(WHEEL_Y - pinY, crossX - pinX), (float) Math.atan2(headY - pinY, headX - pinX), beam, pistonY,
                (float) Math.atan2(tailY - pistonY, tailX - PISTON_X));
    }
}
