package com.norwood.wfcore.power.storage;

import com.gregtechceu.gtceu.common.machine.electric.BatteryBufferMachine;

/** Added to {@link BatteryBufferMachine}. */
public interface BufferAccess {

    void wfcore$state(BatteryBufferMachine.State state);
}
