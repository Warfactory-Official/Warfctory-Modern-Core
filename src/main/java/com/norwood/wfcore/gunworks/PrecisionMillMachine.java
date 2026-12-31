package com.norwood.wfcore.gunworks;

import net.minecraft.sounds.SoundEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.gunworks.client.MillFx;
import com.norwood.wfcore.gunworks.client.PrecisionMillRenderer;

public class PrecisionMillMachine extends MillMachine {

    public static final String[][] SLICES = {
            { " NNNSNNN ", "MW     W ", " W     W ", " W     W ", " TTTTTTT " },
            { " NNNNNNN ", " W     W ", " W     W ", " W     W ", " TTTTTTT " },
            { " NNNNNNNF", " W     WF", " W     W ", " W     W ", " TTTTTTT " },
            { " NNNNNNN ", " W     W ", " W     W ", " W     W ", " TTTTTTT " },
            { " NNNNNNN ", " WWWWWWW ", " WWWWWWW ", " WWWWWWW ", " TTTTTTT " },
    };
    public static final int COLUMN = 4;
    public static final int MONITOR_SIDE = -4, MONITOR_UP = 1, MONITOR_BACK = 0;
    public static final Grade GRADE = new Grade(0.6F, 0.25F, 6);

    private float lastJob = 1;

    public PrecisionMillMachine(BlockEntityCreationInfo info) {
        super(info, GRADE);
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
    public boolean isCutting(float job) {
        return PrecisionCycle.isCutting(job);
    }

    @Override
    protected SoundEvent getStartSound() {
        return WFSounds.MILL_DOOR.get();
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        float job = getJob(0);
        if (isRunning() && lastJob < PrecisionCycle.OPENS && job >= PrecisionCycle.OPENS) {
            play(WFSounds.MILL_DOOR.get(), CUT_AT, 0, 1);
        }
        lastJob = job;
        MillFx.keep(this, at -> PrecisionMillRenderer.tip(this, at));
    }
}
