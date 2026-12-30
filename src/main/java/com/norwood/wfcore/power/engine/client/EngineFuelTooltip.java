package com.norwood.wfcore.power.engine.client;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.power.engine.EngineContent;

/** Engine numbers on the buckets of its fuels. */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class EngineFuelTooltip {

    private EngineFuelTooltip() {}

    @SubscribeEvent
    static void onTooltip(ItemTooltipEvent event) {
        var fuel = EngineContent.TUNING.fuel(event.getItemStack());
        if (fuel == null) return;
        event.getToolTip().add(Component.translatable("wfcore.power.engine.fuel.bucket", (int) fuel.get(EngineContent.FUEL_EU),
                (int) fuel.get(EngineContent.FUEL_TIMING)).withStyle(ChatFormatting.GRAY));
        event.getToolTip().addAll(EngineContent.traits(fuel));
    }
}
