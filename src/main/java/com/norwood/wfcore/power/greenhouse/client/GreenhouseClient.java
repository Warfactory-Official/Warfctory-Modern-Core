package com.norwood.wfcore.power.greenhouse.client;

import net.minecraft.world.level.block.entity.BlockEntityType;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.power.greenhouse.GreenhouseContent;
import com.norwood.wfcore.power.greenhouse.GreenhouseMachine;

@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
final class GreenhouseClient {

    static final MeshKit KIT = new MeshKit(WFCore.id("model/reactor/greenhouse_kit.glb"));

    private GreenhouseClient() {}

    @SubscribeEvent
    @SuppressWarnings("unchecked")
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer((BlockEntityType<GreenhouseMachine>) GreenhouseContent.TOWER.getBlockEntityType(), GreenhouseRenderer::new);
    }
}
