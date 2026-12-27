package com.norwood.wfcore.sensor.client;

import net.minecraft.util.Mth;

import com.norwood.wfcore.sensor.RadarStationMachine;
import com.norwood.wfcore.sensor.SensorStationMachine.Status;
import com.wf.gemrender.ui.Canvas;

/** From above, north up. */
final class RadarStationDisplay extends StationDisplay<RadarStationMachine> {

    static final RadarStationDisplay INSTANCE = new RadarStationDisplay();

    private static final float X = (LEFT + RIGHT) / 2F, Y = 48, R = 31, DEGREE = (float) (Math.PI / 180), BLIP = 1.8F;
    private static final int DISH = 0xFF0A1A18, OFF = 0xFF0C1418, GRID = 0xFF1C4640, RIM = 0xFF2E7566, NORTH = 0xFFB4DCD0;
    private static final int SWEEP = 0x78EBBE, FOE = 0xFF7A4C, FRIEND = 0x78C8EB;
    /** Slices of the sweep's tail, degrees each. */
    private static final int TAIL = 12, SLICE = 5;

    private RadarStationDisplay() {
        super("radar_station", RadarStationMachine.class);
    }

    private static int fade(int rgb, float alpha) {
        return (int) (alpha * 255) << 24 | rgb;
    }

    @Override
    void paint(Canvas canvas, RadarStationMachine station, int colour) {
        boolean on = station.getStatus() == Status.ONLINE;
        canvas.disc(X, Y, R, on ? DISH : OFF);
        for (int i = 1; i < 4; i++) {
            canvas.ring(X, Y, R * i / 4, 0.6F, GRID);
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

    private static void picture(Canvas canvas, RadarStationMachine station) {
        float sweep = station.turn(station.getLevel().getGameTime()) + station.getFrontFacing().toYRot() + 180;
        for (int i = 0; i < TAIL; i++) {
            canvas.sector(X, Y, R, (sweep - 90 - (i + 1) * SLICE) * DEGREE, SLICE * DEGREE, fade(SWEEP, 0.35F * (1 - i / (float) TAIL)));
        }
        canvas.line(X, Y, X + R * Mth.sin(sweep * DEGREE), Y - R * Mth.cos(sweep * DEGREE), 1, fade(SWEEP, 0.9F));
        for (int contact : station.getContacts()) {
            float bearing = RadarStationMachine.bearing(contact);
            float seen = 1 - 0.6F * Mth.positiveModulo(sweep - bearing, 360) / 360;
            float out = R * Math.min(1, RadarStationMachine.distance(contact) / (float) station.getRange());
            float x = X + out * Mth.sin(bearing * DEGREE), y = Y - out * Mth.cos(bearing * DEGREE);
            int rgb = RadarStationMachine.friendly(contact) ? FRIEND : FOE;
            canvas.disc(x, y, BLIP * 1.8F, fade(rgb, 0.3F * seen));
            canvas.disc(x, y, BLIP, fade(rgb, seen));
        }
    }

    @Override
    String figure(RadarStationMachine station) {
        int[] contacts = station.getContacts();
        return contacts.length == 0 ? "" : RadarStationMachine.distance(contacts[0]) + " m";
    }
}
