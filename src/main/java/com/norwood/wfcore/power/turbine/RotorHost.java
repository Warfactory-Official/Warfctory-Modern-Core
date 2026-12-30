package com.norwood.wfcore.power.turbine;

import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** A turbine whose rotors are changed by hand. Implemented by {@code ReactorMachine}s. */
public interface RotorHost {

    RotorRack rack();

    /** Of {@link RotorRack#read}; either side. */
    int[] rotorData();

    /** Shaft at rest, either side. */
    boolean rotorsFree();

    /** Middle of the rotor in {@code slot}, in the world. */
    Vec3 rotorAt(int slot);

    Component rotorName(int slot);

    /** After a change by hand. */
    void rotorsChanged();
}
