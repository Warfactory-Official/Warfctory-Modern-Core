package com.norwood.wfcore.pipeline.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.pipeline.PipeAnchorBlockEntity;
import com.norwood.wfcore.pipeline.Pipelines;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import dev.engine_room.flywheel.lib.visualization.VisualizationHelper;

@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class PipelinesClient {

    private PipelinesClient() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            PipeAnchorVisual.declare();
            SimpleBlockEntityVisualizer.builder(Pipelines.ANCHOR_BE.get())
                    .factory(PipeAnchorVisual::new)
                    .skipVanillaRender(be -> true)
                    .apply();
        });
    }

    public static void refresh(PipeAnchorBlockEntity be) {
        VisualizationHelper.queueUpdate(be);
    }
}
