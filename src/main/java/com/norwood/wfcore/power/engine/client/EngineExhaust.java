package com.norwood.wfcore.power.engine.client;

import com.gregtechceu.gtceu.api.machine.MetaMachine;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.power.client.ExhaustFx;
import com.norwood.wfcore.power.engine.EngineReadout;

/** Tongues of flame as long as the engine is loaded, smoke as black as its fuel is dirty. */
public final class EngineExhaust {

    private static final float COOL = 220, HOT = 480;

    private EngineExhaust() {}

    /** Every client tick. */
    public static void keep(MetaMachine engine, EngineReadout readout, Vec3 mouth, Vec3 way, float reach, float size) {
        if (readout.eu() <= 0) return;
        float load = Mth.clamp((readout.exhaust() - COOL) / HOT, 0.1F, 1), beat = 0.5F + 0.8F * engine.getLevel().random.nextFloat();
        boolean black = readout.dirt() > 1 || readout.knock() > 0;
        ExhaustFx.keep(engine, mouth, way, reach, size * load * beat, (black ? 0.7F : 0.15F) * (0.5F + load) * Math.min(1, size), black ? 0x262626 : 0x707070, false);
    }
}
