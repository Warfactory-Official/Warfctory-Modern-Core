package com.norwood.wfcore.gunworks;

import net.minecraft.sounds.SoundEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.gunworks.client.BasicMillRenderer;
import com.norwood.wfcore.gunworks.client.MillFx;

public class BasicMillMachine extends MillMachine {

    public static final String[][] SLICES = {
            { " NLSLNF", " TTTTT ", "       ", "       ", "       " },
            { " NNCNNF", "MVVT   ", " PPT   ", "   T   ", "   T   " },
            { " NNNNNF", " VVTTT ", " PPT   ", "   T   ", "       " },
    };
    public static final int COLUMN = 3;
    /** Of the monitor, from the controller. */
    public static final int MONITOR_SIDE = -3, MONITOR_UP = 1, MONITOR_BACK = 1;
    public static final Grade GRADE = new Grade(0.45F, 0, 3);

    public BasicMillMachine(BlockEntityCreationInfo info) {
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
        return MillCycle.isCutting(job);
    }

    @Override
    protected SoundEvent getStartSound() {
        return WFSounds.MILL_VICE.get();
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        MillFx.keep(this, job -> BasicMillRenderer.tip(this, job));
    }
}
