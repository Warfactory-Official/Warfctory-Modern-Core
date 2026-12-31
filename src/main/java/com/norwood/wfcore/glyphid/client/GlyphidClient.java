package com.norwood.wfcore.glyphid.client;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.glyphid.Broods;
import com.norwood.wfcore.glyphid.FarmDesk;
import com.norwood.wfcore.glyphid.FarmMachine;
import com.norwood.wfcore.glyphid.GlyphidContent;
import com.norwood.wfcore.glyphid.IncubatorMachine;

final class GlyphidClient {

    static final MeshKit FARM = new MeshKit(WFCore.id("model/reactor/glyphid_farm_kit.glb"));
    static final MeshKit INCUBATOR = new MeshKit(WFCore.id("model/reactor/glyphid_incubator_kit.glb"));

    private GlyphidClient() {}

    @EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Setup {

        @SubscribeEvent
        @SuppressWarnings("unchecked")
        public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer((BlockEntityType<FarmMachine>) GlyphidContent.FARM.getBlockEntityType(), context -> new FarmRenderer());
            event.registerBlockEntityRenderer((BlockEntityType<IncubatorMachine>) GlyphidContent.INCUBATOR.getBlockEntityType(), context -> new IncubatorRenderer());
        }
    }

    @EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
    static final class Tips {

        /** What an egg gives, what a feed makes her lay. */
        @SubscribeEvent
        public static void onTooltip(ItemTooltipEvent event) {
            Broods.Brood brood = Broods.brood(event.getItemStack());
            if (brood != null) {
                Component made = brood.item() != null ? Component.literal(brood.count() + "x ").append(brood.stack().getHoverName()) :
                        Component.literal(brood.millibuckets() + " mB ").append(brood.liquid().getFluidType().getDescription());
                event.getToolTip().add(Component.translatable("wfcore.glyphid.egg.gives", made).withStyle(ChatFormatting.GRAY));
            }
            Broods.Feed feed = Broods.feed(event.getItemStack());
            if (feed != null && event.getFlags().hasShiftDown()) {
                event.getToolTip().add(Component.translatable("wfcore.glyphid.feed", FarmDesk.caste(feed.caste())).withStyle(ChatFormatting.GRAY));
            }
        }
    }
}
