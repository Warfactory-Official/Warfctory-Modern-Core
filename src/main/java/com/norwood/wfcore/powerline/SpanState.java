package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.common.pipelike.cable.AveragingPerTickCounter;
import com.gregtechceu.gtceu.common.pipelike.cable.PerTickLongCounter;
import com.gregtechceu.gtceu.utils.GTMath;

import net.minecraft.world.level.Level;

/** Electrical state of one span, held by its owner end. Same counters/heat model as GT {@code CableBlockEntity}. */
final class SpanState {

    static final int DEFAULT_TEMP = 293;
    static final int MELT_TEMP = 3000;
    static final int INSULATION_MELT_TEMP = 1500;

    final PerTickLongCounter maxVoltage = new PerTickLongCounter();
    final AveragingPerTickCounter averageVoltage = new AveragingPerTickCounter();
    final AveragingPerTickCounter averageAmperage = new AveragingPerTickCounter();
    private final PerTickLongCounter acFlow = new PerTickLongCounter();
    int temperature = DEFAULT_TEMP;
    int heatQueue;
    volatile boolean removed;

    void applyHeat(int amount) {
        heatQueue += amount;
    }

    void incrementAmperage(Level level, long amps, long voltage, long maxAmperage) {
        if (voltage > maxVoltage.get(level)) maxVoltage.set(level, voltage);
        averageVoltage.increment(level, voltage * amps);
        averageAmperage.increment(level, amps);
        int dif = GTMath.saturatedCast(averageAmperage.getLast(level) - maxAmperage);
        if (dif > 0) applyHeat(dif * 40);
    }

    synchronized long acHeadroom(Level level, long throughput) {
        return Math.max(0, throughput - acFlow.get(level));
    }

    synchronized void acUse(Level level, long amount) {
        acFlow.increment(level, amount);
    }

    /** EU moved this tick or last. */
    synchronized long acLive(Level level) {
        return Math.max(acFlow.get(level), acFlow.getLast(level));
    }

    boolean hot() {
        return heatQueue > 0 || temperature > DEFAULT_TEMP;
    }

    /** GT reads the current tick only; BE tick order vs the pushing machine is arbitrary => also last tick. */
    long liveVoltage(Level level) {
        return Math.max(maxVoltage.get(level), maxVoltage.getLast(level));
    }
}
