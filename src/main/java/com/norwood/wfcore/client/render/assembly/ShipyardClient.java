package com.norwood.wfcore.client.render.assembly;

import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.integration.combinedassault.VehicleGate;

/** Keeps {@link ShipyardLines} unloaded without CA. */
@EventBusSubscriber(modid = WFCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ShipyardClient {

    private ShipyardClient() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        if (VehicleGate.isLoaded()) {
            event.enqueueWork(ShipyardLines::install);
        }
    }

    @SubscribeEvent
    public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        if (VehicleGate.isLoaded()) {
            event.registerReloadListener((ResourceManagerReloadListener) manager -> ShipyardLines.clear());
        }
    }
}
