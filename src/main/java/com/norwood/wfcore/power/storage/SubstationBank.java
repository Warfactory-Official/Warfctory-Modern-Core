package com.norwood.wfcore.power.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.Map;

/** Added to the Power Substation's energy bank: one wear value per battery type. */
public interface SubstationBank {

    /** Binds the bank to its site; called before the structure hands it its batteries. */
    void wfcore$site(ServerLevel level, BlockPos pos);

    /**
     * Stores {@code offered} grid EU less the round trip loss.
     *
     * @return the grid EU used up
     */
    long wfcore$charge(long offered);

    /** Self discharge over {@code ticks}; not use, so it wears nothing. {@code multiplier} scales the setting. */
    void wfcore$leak(long ticks, double multiplier);

    /** Turns the EU discharged since the last call into wear. */
    void wfcore$settle();

    /** Wear per battery type present. */
    Map<String, BatteryWear> wfcore$wear();

    int wfcore$blocks();

    void wfcore$refurbish();

    /** Share of the normal charging rate, below 1 in the cold. */
    double wfcore$chargeFactor();
}
