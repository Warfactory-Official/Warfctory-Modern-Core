package com.norwood.wfcore.rack;

/** What of a rack moves on screen; advanced by its renderer. */
public final class RackMotion {

    public static final int HISTORY = 22;
    /** px, share of the tilt, turns, share of the way to full speed; each per tick */
    private static final float SLIDE = 2.5F, TIP = 0.15F, SPIN = 0.09F, SPIN_UP = 0.03F;
    /** A tilted shelf rights itself this long before it slides. */
    static final int TIP_TICKS = (int) Math.ceil(1 / TIP);
    private static final int SAMPLE_TICKS = 20;

    /** px each shelf stands out. */
    public final float[] slide = new float[RackAim.SHELVES];
    /** Share of each shelf's {@link RackAim#tilt}; only a shelf all the way out tilts. */
    public final float[] tilt = new float[RackAim.SHELVES];
    /** Load, oldest first. */
    public final float[] history = new float[HISTORY];
    /** Radians. */
    public float fan;
    /** The row's hum plays from this rack. */
    public boolean humming;
    private float spin;
    private double time = Double.NaN;
    private long sampled;

    /** Share of full speed. */
    public static float fanSpeed(ServerRackMachine rack) {
        ServerRackMachine.Status status = rack.getStatus();
        return !status.on() ? 0 : status == ServerRackMachine.Status.OVERHEATED ? 1 :
                Math.clamp((rack.getTemperature() - 15) / 70F, 0.2F, 1);
    }

    /** @param now game time with the partial tick */
    public void advance(ServerRackMachine rack, double now) {
        boolean first = Double.isNaN(time);
        float dt = first ? 0 : (float) Math.max(0, now - time);
        time = now;
        for (int k = 0; k < slide.length; k++) {
            boolean open = rack.getOpenShelf() == k;
            float out = open || tilt[k] > 0 ? RackAim.TRAVEL : 0, tipped = open && slide[k] == RackAim.TRAVEL ? 1 : 0;
            slide[k] = first ? out : slide[k] + Math.clamp(out - slide[k], -SLIDE * dt, SLIDE * dt);
            tilt[k] = first ? open ? 1 : 0 : tilt[k] + Math.clamp(tipped - tilt[k], -TIP * dt, TIP * dt);
        }
        float wanted = fanSpeed(rack);
        spin = first ? wanted : spin + Math.clamp(wanted - spin, -SPIN_UP * dt, SPIN_UP * dt);
        fan = (fan + spin * SPIN * dt * (float) (2 * Math.PI)) % (float) (2 * Math.PI);
        long sample = (long) now / SAMPLE_TICKS;
        if (sample != sampled) {
            sampled = sample;
            System.arraycopy(history, 1, history, 0, HISTORY - 1);
            history[HISTORY - 1] = rack.getLoad();
        }
    }
}
