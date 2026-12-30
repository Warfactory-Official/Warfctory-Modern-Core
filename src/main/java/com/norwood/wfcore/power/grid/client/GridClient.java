package com.norwood.wfcore.power.grid.client;

import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

import com.gregtechceu.gtceu.common.data.machines.GTMultiMachines;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFMachines;

/** Accents of the transformers and the substation. */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class GridClient {

    static final ModelResourceLocation FINS = model("lt_fins");
    static final ModelResourceLocation TANK = model("lt_tank");
    static final ModelResourceLocation BUSHING = model("lt_bushing");
    static final ModelResourceLocation WARNING = model("warning_plate");
    static final ModelResourceLocation WINDOW = model("at_window");
    static final ModelResourceLocation WINDOW_CORE = model("at_window_core");
    static final ModelResourceLocation WINDOW_GLASS = model("at_window_glass");
    static final ModelResourceLocation DOME = model("at_dome");
    static final ModelResourceLocation DOME_CORE = model("at_dome_core");
    static final ModelResourceLocation INSULATOR = model("at_insulator");
    static final ModelResourceLocation GAUGE = model("gauge_frame");
    static final ModelResourceLocation SEGMENT = model("gauge_segment");

    private GridClient() {}

    private static ModelResourceLocation model(String name) {
        return ModelResourceLocation.standalone(WFCore.id("block/grid/" + name));
    }

    @SubscribeEvent
    public static void onModels(ModelEvent.RegisterAdditional event) {
        for (ModelResourceLocation model : new ModelResourceLocation[] { FINS, TANK, BUSHING, WARNING, WINDOW,
                WINDOW_CORE, WINDOW_GLASS, DOME, DOME_CORE, INSULATOR, GAUGE, SEGMENT }) {
            event.register(model);
        }
    }

    /** Deferred: Registrate puts the machines' own renderers in place during this event. */
    @SubscribeEvent
    public static void onSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            replace(WFMachines.LARGE_TRANSFORMER.getBlockEntityType(), LargeTransformerRenderer::new);
            replace(GTMultiMachines.ACTIVE_TRANSFORMER.getBlockEntityType(), ActiveTransformerRenderer::new);
            replace(GTMultiMachines.POWER_SUBSTATION.getBlockEntityType(), SubstationRenderer::new);
        });
    }

    @SuppressWarnings("unchecked")
    private static void replace(BlockEntityType<?> type, BlockEntityRendererProvider<BlockEntity> renderer) {
        BlockEntityRenderers.register((BlockEntityType<BlockEntity>) type, renderer);
    }
}
