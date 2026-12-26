package com.norwood.wfcore.client.render.assembly;

import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.integration.combinedassault.VehicleGate;

/** CA-free entry to {@link AircraftLines}. */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class AircraftLineEvents {

    private AircraftLineEvents() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            if (VehicleGate.isLoaded()) {
                AircraftLines.install();
            }
        });
    }

    @SubscribeEvent
    public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        if (VehicleGate.isLoaded()) {
            event.registerReloadListener((ResourceManagerReloadListener) manager -> AircraftLines.clear());
        }
    }
}
