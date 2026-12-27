package com.norwood.wfcore.sensor.client;

import net.minecraft.util.Mth;

import com.norwood.wfcore.sensor.SensorStationMachine.Status;
import com.norwood.wfcore.sensor.ThermalStationMachine;
import com.wf.gemrender.ui.Canvas;

/** All round, the front in the middle; near = low. */
final class ThermalDisplay extends StationDisplay<ThermalStationMachine> {

    static final ThermalDisplay INSTANCE = new ThermalDisplay();

    private static final int TOP = 19, HORIZON = 34, BOTTOM = 71, COMPASS_Y = 73;
    private static final int SKY = 0xFF0C0A22, HAZE = 0xFF2C1650, GROUND = 0xFF120A2A, OFF = 0xFF0C1418, VIEW = 0x20FFC890, TICK = 0xFF5E6E78;
    private static final int[] HEAT = { 0x50A0288C, 0xA0E04A3C, 0xFFFFA038, 0xFFFFF4C8 };
    private static final int[] FRIEND = { 0x4028508C, 0xA02E84B4, 0xFF60C8D8, 0xFFE0FCFF };
    private static final float VIEW_HALF = 14, LARGE = 9, SMALL = 3.5F;
    private static final String[] COMPASS = { "N", "E", "S", "W" };

    private ThermalDisplay() {
        super("thermal_station", ThermalStationMachine.class);
    }

    private static float across(float degrees) {
        return (LEFT + RIGHT) / 2F + Mth.wrapDegrees(degrees) * (RIGHT - LEFT) / 360F;
    }

    @Override
    void paint(Canvas canvas, ThermalStationMachine station, int colour) {
        if (station.getStatus() != Status.ONLINE) {
            canvas.fill(LEFT, TOP, RIGHT, BOTTOM, OFF);
            return;
        }
        float front = station.getFrontFacing().toYRot() + 180;
        canvas.gradient(LEFT, TOP, RIGHT, HORIZON, SKY, HAZE);
        canvas.gradient(LEFT, HORIZON, RIGHT, BOTTOM, HAZE, GROUND);
        canvas.pushClip(LEFT, TOP, RIGHT, BOTTOM);
        float view = across(station.getYaw()), half = VIEW_HALF * (RIGHT - LEFT) / 360F;
        canvas.fill(view - half, TOP, view + half, BOTTOM, VIEW);
        int[] contacts = station.getContacts();
        for (int i = contacts.length - 1; i >= 0; i--) {
            float near = 1 - Math.min(1, ThermalStationMachine.distance(contacts[i]) / (float) station.getRange());
            float x = across(ThermalStationMachine.bearing(contacts[i]) - front), y = Mth.lerp(near, HORIZON, BOTTOM - 6);
            float r = Mth.lerp(near, SMALL, LARGE);
            int[] ramp = ThermalStationMachine.friendly(contacts[i]) ? FRIEND : HEAT;
            for (int k = 0; k < ramp.length; k++) {
                canvas.disc(x, y, r * (1 - k * 0.24F), ramp[k]);
            }
        }
        canvas.popClip();
        for (int i = 0; i < COMPASS.length; i++) {
            float x = across(i * 90 - front);
            canvas.push().translate(Math.clamp(x, LEFT + 2, RIGHT - 2), COMPASS_Y).scale(0.8F);
            canvas.text(COMPASS[i], -3, 0, TICK, false);
            canvas.pop();
        }
    }

    @Override
    String figure(ThermalStationMachine station) {
        int[] contacts = station.getContacts();
        return contacts.length == 0 ? "" : ThermalStationMachine.distance(contacts[0]) + " m";
    }
}
