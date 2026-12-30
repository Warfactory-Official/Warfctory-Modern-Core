package com.norwood.wfcore.power.solaris.client;

import net.minecraft.world.level.block.entity.BlockEntityType;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.power.solaris.SolarisContent;
import com.norwood.wfcore.power.solaris.SolarisMachine;

@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
final class SolarisClient {

    static final MeshKit KIT = new MeshKit(WFCore.id("model/reactor/solaris_kit.glb"));

    private SolarisClient() {}

    @SubscribeEvent
    @SuppressWarnings("unchecked")
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer((BlockEntityType<SolarisMachine>) SolarisContent.FURNACE.getBlockEntityType(), SolarisRenderer::new);
        event.registerBlockEntityRenderer(SolarisContent.MIRROR_BE.get(), MirrorRenderer::new);
    }
}
