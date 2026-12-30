package com.norwood.wfcore.screen;

import net.minecraft.nbt.CompoundTag;

/** A machine a {@link ControlScreenBlock} can be linked to. It calls {@link ScreenFeed#serve} every server tick. */
public interface ScreenSource {

    /** Id of its page in {@link ScreenPages}. */
    String screenPage();

    /** What the page shows. */
    void writeScreen(CompoundTag out);

    /** The value of the graph over the last minute, 0 to 1. */
    double screenTrend();

    /** Every tick while a screen shows it. */
    default void watched() {}

    /** A button of the page was pressed. Runs in the machine's own tick. */
    void pressScreen(int button);
}
