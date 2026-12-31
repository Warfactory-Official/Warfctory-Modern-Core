package com.norwood.wfcore.gunworks;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.sensor.client.MotorLoop;

/** Rounds by the tray: cases pressed, filled, bullets seated. */
public class AmmoPressMachine extends GunworksMachine {

    public static final String[][] SLICES = {
            { "NNNNSNNN", "M       ", "        ", "        " },
            { "NNNNNNNN", "        ", "        ", "        " },
            { "NNNNNNNN", "F   F   ", "    F   ", "        " },
    };
    public static final int COLUMN = 4;
    public static final int MONITOR_SIDE = -4, MONITOR_UP = 1, MONITOR_BACK = 0;
    public static final int TRAYS = 3;
    /** Of a step: cases pressed, bullets seated, powder from and to. */
    public static final float HIT = 0.16F, SEATED = 0.2F, FILL_FROM = 0.07F, FILL_TO = 0.84F;

    private final WorkLine line = new WorkLine(TRAYS);

    public AmmoPressMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    @Override
    protected String[][] slices() {
        return SLICES;
    }

    @Override
    protected int column() {
        return COLUMN;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        line.tick(this);
        if (line.passed(0, HIT) || line.passed(2, SEATED)) {
            play(WFSounds.AMMO_PRESS_FORM.get(), 1, 1, 1);
        }
        MotorLoop.keep(this, WFSounds.AMMO_PRESS_FILL.get(), 1, 1, 1, () -> isFilling() ? 1 : 0);
    }

    private boolean isFilling() {
        float clock = line.getClock(this, 0);
        return !line.at(1).isEmpty() && clock > FILL_FROM && clock < FILL_TO;
    }

    public WorkLine getLine() {
        return line;
    }
}
