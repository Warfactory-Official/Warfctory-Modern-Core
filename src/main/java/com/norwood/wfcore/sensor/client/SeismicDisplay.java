package com.norwood.wfcore.sensor.client;

import net.minecraft.util.Mth;

import com.norwood.wfcore.sensor.SeismicStationMachine;
import com.norwood.wfcore.sensor.SensorStationMachine.Status;
import com.wf.gemrender.ui.Canvas;

final class SeismicDisplay extends StationDisplay<SeismicStationMachine> {

    static final SeismicDisplay INSTANCE = new SeismicDisplay();

    private static final int GRID = 0xFF12282A;
    private static final int TOP = 24, BOTTOM = 76, SAMPLES = 52;
    private static final float MIDDLE = (TOP + BOTTOM) / 2F, FULL = (BOTTOM - TOP) / 2F - 2;
    /** Ticks between samples; ticks a blast rings on. */
    private static final int STEP = 2, RINGS = 70;
    private static final float LOUD = 24;

    private final float[] trace = new float[SAMPLES * 2];

    private SeismicDisplay() {
        super("seismic_station", SeismicStationMachine.class);
    }

    @Override
    void paint(Canvas canvas, SeismicStationMachine station, int colour) {
        for (int i = 0; i <= 4; i++) {
            float y = TOP + i * (BOTTOM - TOP) / 4F;
            canvas.fill(LEFT, y, RIGHT, y + 0.7F, GRID);
        }
        long now = station.getLevel().getGameTime();
        for (int i = 0; i < SAMPLES; i++) {
            trace[i * 2] = LEFT + i * (RIGHT - LEFT) / (SAMPLES - 1F);
            trace[i * 2 + 1] = MIDDLE -
                    (station.getStatus() == Status.ONLINE ? sample(station, now / STEP - SAMPLES + 1 + i) * FULL : 0);
        }
        canvas.polyline(trace, SAMPLES, 1.2F, false, colour);
    }

    /** -1 .. 1 */
    private static float sample(SeismicStationMachine station, long at) {
        float noise = 0.05F * (Mth.sin(at * 1.7F) + Mth.sin(at * 2.9F + 1));
        float age = at * STEP - station.getHeardAt();
        if (station.getHeardAt() == 0 || age < 0 || age > RINGS) {
            return noise;
        }
        float strength = Math.clamp(0.35F + station.getHeardPower() / LOUD, 0, 0.9F);
        return noise + strength * (float) Math.exp(-age / 18) * Mth.cos(at * 2.4F);
    }
}
