package com.norwood.wfcore.integration.warforge.client;

import com.flansmod.warforge.client.util.ScreenSpaceUtil;

/** Call only with WarForge loaded. Kept out of the mixin: WarForge types merged into Jade's class break it without WarForge. */
public final class WarforgeHud {

    private WarforgeHud() {}

    public static int topColumnBottom() {
        return ScreenSpaceUtil.currentY(ScreenSpaceUtil.ScreenPos.TOP);
    }
}
