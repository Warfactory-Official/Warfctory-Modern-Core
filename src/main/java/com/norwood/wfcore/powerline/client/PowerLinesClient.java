package com.norwood.wfcore.powerline.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.powerline.PowerLines;
import com.norwood.wfcore.powerline.PylonBlockEntity;
import com.norwood.wfcore.powerline.PylonProbe;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import dev.engine_room.flywheel.lib.visualization.VisualizationHelper;

@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class PowerLinesClient {

    private PowerLinesClient() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            PylonModels.declare();
            PylonProbe.registerClient();
            SimpleBlockEntityVisualizer.builder(PowerLines.PYLON_BE.get())
                    .factory(PylonVisual::new)
                    .skipVanillaRender(be -> true)
                    .apply();
        });
    }

    public static void refresh(PylonBlockEntity be) {
        VisualizationHelper.queueUpdate(be);
    }
}
