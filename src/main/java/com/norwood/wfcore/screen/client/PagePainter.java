package com.norwood.wfcore.screen.client;

import java.util.List;

import com.norwood.wfcore.screen.ScreenPages;
import net.minecraft.nbt.CompoundTag;

/** Draws one page. Its buttons come from {@link ScreenPages}, so what is drawn is what is pressed. */
@FunctionalInterface
public interface PagePainter {

    /**
     * @param far     too far off to read: state and one big number only, no buttons
     * @param hovered id of the button looked at, -1 = none
     * @param time    in ticks
     */
    void paint(Terminal terminal, CompoundTag data, List<ScreenPages.Button> buttons, boolean far, int hovered, float time);
}
