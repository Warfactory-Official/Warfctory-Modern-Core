package com.norwood.wfcore.sensor.client;

import net.minecraft.util.Mth;

import com.norwood.wfcore.sensor.SensorStationMachine.Status;
import com.norwood.wfcore.sensor.SonarStationMachine;
import com.wf.gemrender.ui.Canvas;

/** From above, north up; root scale. */
final class SonarDisplay extends StationDisplay<SonarStationMachine> {

    static final SonarDisplay INSTANCE = new SonarDisplay();

    private static final float X = (LEFT + RIGHT) / 2F, Y = 48, R = 31;
    private static final int WATER = 0xFF06222C, OFF = 0xFF0C1418, GRID = 0xFF164A54, RIM = 0xFF2A7C86, NORTH = 0xFFB4DCE0;
    private static final int SWEEP = 0x5AFFD0, FOE = 0xFF9A4C, FRIEND = 0x78EBBE;
    /** Ticks a turn; slices of its tail, degrees each. */
    private static final int TURN = 100, TAIL = 10, SLICE = 5;
    private static final float DEGREE = (float) (Math.PI / 180), BLIP = 2.6F;

    private SonarDisplay() {
        super("sonar_station", SonarStationMachine.class);
    }

    private static int fade(int rgb, float alpha) {
        return (int) (Math.clamp(alpha, 0, 1) * 255) << 24 | rgb;
    }

    @Override
    void paint(Canvas canvas, SonarStationMachine station, int colour) {
        boolean on = station.getStatus() == Status.ONLINE;
        canvas.disc(X, Y, R, on ? WATER : OFF);
        for (int i = 1; i < 3; i++) {
            canvas.ring(X, Y, R * i / 3, 0.6F, GRID);
        }
        canvas.fill(X - R, Y - 0.3F, X + R, Y + 0.3F, GRID);
        canvas.fill(X - 0.3F, Y - R, X + 0.3F, Y + R, GRID);
        if (on) {
            picture(canvas, station);
        }
        canvas.ring(X, Y, R, 1.2F, on ? RIM : GRID);
        canvas.triangle(X, Y - R - 3, X - 2, Y - R + 1.5F, X + 2, Y - R + 1.5F, NORTH);
        canvas.text("N", X + 4, Y - R - 5, NORTH, false);
    }

    private static void picture(Canvas canvas, SonarStationMachine station) {
        float turn = station.getLevel().getGameTime() % TURN * 360F / TURN;
        for (int i = 0; i < TAIL; i++) {
            canvas.sector(X, Y, R, (turn - 90 - (i + 1) * SLICE) * DEGREE, SLICE * DEGREE, fade(SWEEP, 0.3F * (1 - i / (float) TAIL)));
        }
        canvas.line(X, Y, X + R * Mth.sin(turn * DEGREE), Y - R * Mth.cos(turn * DEGREE), 1, fade(SWEEP, 0.9F));
        boolean pinging = station.isPinging();
        if (pinging) {
            float run = station.getPingAge(0) / SonarStationMachine.PING;
            canvas.ring(X, Y, R * run, 1.6F, fade(SWEEP, 1 - run));
        }
        for (int contact : station.getContacts()) {
            float bearing = SonarStationMachine.bearing(contact);
            float seen = 1 - 0.7F * Mth.positiveModulo(turn - bearing, 360) / 360;
            float out = R * Mth.sqrt(Math.min(1, SonarStationMachine.distance(contact) / (float) station.getRange()));
            float dx = Mth.sin(bearing * DEGREE), dy = -Mth.cos(bearing * DEGREE);
            int rgb = SonarStationMachine.friendly(contact) ? FRIEND : FOE;
            if (!pinging) {
                canvas.line(X, Y, X + R * dx, Y + R * dy, 1.2F, fade(rgb, 0.45F * seen));
            }
            canvas.disc(X + out * dx, Y + out * dy, BLIP * 1.8F, fade(rgb, 0.3F * seen));
            canvas.disc(X + out * dx, Y + out * dy, BLIP, fade(rgb, seen));
        }
    }

    /** Distance is a guess unless pinging. */
    @Override
    String figure(SonarStationMachine station) {
        int[] contacts = station.getContacts();
        return contacts.length == 0 ? "" : (station.isPinging() ? "" : "~") + SonarStationMachine.distance(contacts[0]) + " m";
    }
}
