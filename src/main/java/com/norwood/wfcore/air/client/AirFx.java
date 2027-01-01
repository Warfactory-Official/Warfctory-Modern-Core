package com.norwood.wfcore.air.client;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.air.AirCollectorMachine;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.power.client.Vapour;
import com.norwood.wfcore.power.turbine.RotorControls;
import com.norwood.wfcore.sensor.client.MotorLoop;

import static com.norwood.wfcore.air.AirCollectorMachine.*;

/** Hum of the fans, cold mist over the vents. */
public final class AirFx {

    private static final int MIST = 0xE8F4FA, LIFE = 50;

    private AirFx() {}

    /** Every client tick of a formed machine. */
    public static void keep(AirCollectorMachine air) {
        RotorControls.keep(air);
        MotorLoop.keep(air, WFSounds.AIR_FAN_RUN.get(), BlockPos.containing(air.rotorAt(1)), 1.5F, () -> air.readout(SPIN) / 100.0);
        int state = air.readout(STATE);
        if (state != WORKING && state != WEAK || air.getLevel().getGameTime() % 3 != 0) return;
        RandomSource random = air.getLevel().random;
        Vec3 from = air.point(-3.5, 10.5, random.nextBoolean() ? 1.7 : 3.3);
        Vapour.of(air, air.getLevel(), from, MIST, 1).puff(from, new Vec3(0.2 * random.nextGaussian(), 1.1, 0.2 * random.nextGaussian()), LIFE, 0.5F);
    }
}
