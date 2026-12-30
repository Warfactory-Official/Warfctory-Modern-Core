package com.norwood.wfcore.reactor.client;

import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.crane.CraneContent;
import com.norwood.wfcore.reactor.crane.CraneMachine;
import com.norwood.wfcore.reactor.crane.client.CraneRenderer;
import com.norwood.wfcore.reactor.pile.PileContent;
import com.norwood.wfcore.reactor.pile.PileMachine;
import com.norwood.wfcore.reactor.pile.client.PileRenderer;
import com.norwood.wfcore.reactor.pwr.PwrContent;
import com.norwood.wfcore.reactor.pwr.PwrMachine;
import com.norwood.wfcore.reactor.pwr.client.PwrRenderer;
import com.norwood.wfcore.reactor.rbmk.RbmkContent;
import com.norwood.wfcore.reactor.rbmk.RbmkMachine;
import com.norwood.wfcore.reactor.rbmk.client.RbmkRenderer;
import com.norwood.wfcore.reactor.research.ResearchReactorContent;
import com.norwood.wfcore.reactor.research.ResearchReactorMachine;
import com.norwood.wfcore.reactor.research.client.ResearchReactorRenderer;
import com.norwood.wfcore.reactor.watz.WatzContent;
import com.norwood.wfcore.reactor.watz.WatzMachine;
import com.norwood.wfcore.reactor.watz.WatzPumpMachine;
import com.norwood.wfcore.reactor.watz.client.WatzPumpRenderer;
import com.norwood.wfcore.reactor.watz.client.WatzRenderer;
import com.norwood.wfcore.reactor.zirnox.ZirnoxContent;
import com.norwood.wfcore.reactor.zirnox.ZirnoxMachine;
import com.norwood.wfcore.reactor.zirnox.client.ZirnoxRenderer;

@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ReactorClient {

    private ReactorClient() {}

    @SubscribeEvent
    public static void onSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> RodModels.carried(ReactorContent.RODS));
        event.enqueueWork(ResearchReactorRenderer::registerLights);
    }

    @SubscribeEvent
    public static void onItemDecorations(RegisterItemDecorationsEvent event) {
        RodMark.register(event);
    }

    @SubscribeEvent
    @SuppressWarnings("unchecked")
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer((BlockEntityType<PileMachine>) PileContent.CHICAGO_PILE.getBlockEntityType(),
                PileRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<ZirnoxMachine>) ZirnoxContent.ZIRNOX.getBlockEntityType(),
                ZirnoxRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<RbmkMachine>) RbmkContent.RBMK.getBlockEntityType(),
                RbmkRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<PwrMachine>) PwrContent.PWR.getBlockEntityType(),
                PwrRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<WatzMachine>) WatzContent.WATZ.getBlockEntityType(),
                WatzRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<WatzPumpMachine>) WatzContent.PUMP.getBlockEntityType(),
                WatzPumpRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<ResearchReactorMachine>) ResearchReactorContent.RESEARCH_REACTOR.getBlockEntityType(),
                ResearchReactorRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<CraneMachine>) CraneContent.CRANE.getBlockEntityType(),
                CraneRenderer::new);
    }
}
