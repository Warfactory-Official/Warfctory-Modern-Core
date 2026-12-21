package com.norwood.wfcore.client.gui;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;

import com.norwood.wfcore.WFCore;

@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class TooltipTheme {
    private TooltipTheme() {}

    @SubscribeEvent
    public static void onColor(RenderTooltipEvent.Color event) {
        int border = VanillaTheme.tooltipBorder();
        event.setBackground(VanillaTheme.tooltipBackground());
        event.setBorderStart(border);
        event.setBorderEnd(border);
    }
}
