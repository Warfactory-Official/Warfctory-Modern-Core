package com.norwood.wfcore.gunworks;

import java.util.Arrays;

import net.minecraft.world.item.ItemStack;

/** Client: what stands at each station of a line. A job brings one item in and moves the rest on; without jobs the line runs empty. */
public final class WorkLine {

    private static final float DONE = 0.9F, STARTED = 0.3F;
    /** Ticks without a job before the line goes on alone. */
    private static final int PATIENCE = 10;

    private final ItemStack[] stations;
    private float clock, before;
    private int length = 1, idle;
    private boolean moving;

    public WorkLine(int stations) {
        this.stations = new ItemStack[stations];
        Arrays.fill(this.stations, ItemStack.EMPTY);
    }

    /** Every client tick. @return what left the last station, else empty */
    public ItemStack tick(GunworksMachine machine) {
        ItemStack left = ItemStack.EMPTY;
        before = moving ? clock : machine.getJob(0);
        if (machine.isRunning()) {
            float job = machine.getJob(0);
            if (stations[0].isEmpty() || job < clock - STARTED) {
                left = shift(machine.getMaking());
            }
            clock = job;
            length = machine.getJobLength();
            moving = true;
            idle = 0;
        } else if (moving && clock >= DONE && ++idle > PATIENCE) {
            left = shift(ItemStack.EMPTY);
            clock = 0;
            idle = 0;
            moving = !isEmpty();
        } else if (moving && stations[0].isEmpty()) {
            clock = Math.min(1, clock + 1F / length);
        }
        return left;
    }

    private ItemStack shift(ItemStack next) {
        ItemStack left = stations[stations.length - 1];
        System.arraycopy(stations, 0, stations, 1, stations.length - 1);
        stations[0] = next;
        return left;
    }

    /** Of the step, in the last tick, with something at the station. */
    public boolean passed(int station, float at) {
        return !stations[station].isEmpty() && clock >= at && (before < at || clock < before);
    }

    private boolean isEmpty() {
        return Arrays.stream(stations).allMatch(ItemStack::isEmpty);
    }

    public ItemStack at(int station) {
        return stations[station];
    }

    /** 0 .. 1 of the step in work. */
    public float getClock(GunworksMachine machine, float partialTick) {
        return machine.isRunning() ? machine.getJob(partialTick) : moving && stations[0].isEmpty() ? Math.min(1, clock + partialTick / length) : clock;
    }
}
