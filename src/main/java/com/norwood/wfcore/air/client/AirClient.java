package com.norwood.wfcore.air.client;

import net.minecraft.world.level.block.entity.BlockEntityType;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.air.AirCollectorMachine;
import com.norwood.wfcore.air.AirContent;
import com.norwood.wfcore.client.render.gltf.MeshKit;

@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
final class AirClient {

    static final MeshKit KIT = new MeshKit(WFCore.id("model/reactor/air_collector_kit.glb"));

    private AirClient() {}

    @SubscribeEvent
    @SuppressWarnings("unchecked")
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer((BlockEntityType<AirCollectorMachine>) AirContent.COLLECTOR.getBlockEntityType(), context -> new AirRenderer());
    }
}
