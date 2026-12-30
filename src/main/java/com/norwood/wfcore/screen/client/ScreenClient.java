package com.norwood.wfcore.screen.client;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.crane.CraneContent;
import com.norwood.wfcore.reactor.crane.client.CranePainter;
import com.norwood.wfcore.reactor.screens.ReactorPages;
import com.norwood.wfcore.reactor.screens.client.ReactorPagePainter;
import com.norwood.wfcore.reactor.zirnox.client.ZirnoxPainter;
import com.norwood.wfcore.screen.ControlScreenBlock;
import com.norwood.wfcore.screen.ScreenContent;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.common.NeoForge;

@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ScreenClient {

    private ScreenClient() {}

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        ControlScreenRenderer.register("zirnox", new ZirnoxPainter());
        ControlScreenRenderer.register("rod_crane", new CranePainter());
        ReactorPages.ALL.forEach(page -> ControlScreenRenderer.register(page.id, new ReactorPagePainter(page)));
        event.registerBlockEntityRenderer(ScreenContent.SCREEN_BE.get(), ControlScreenRenderer::new);
        NeoForge.EVENT_BUS.addListener(ScreenClient::onOutline);
    }

    /** No block outline across the glass. */
    private static void onOutline(RenderHighlightEvent.Block event) {
        BlockHitResult hit = event.getTarget();
        BlockState state = Minecraft.getInstance().level.getBlockState(hit.getBlockPos());
        if (CraneContent.isConsole(state)) event.setCanceled(true);
        if (state.is(ScreenContent.SCREEN.get()) && hit.getDirection() == state.getValue(ControlScreenBlock.FACING)) event.setCanceled(true);
    }
}
