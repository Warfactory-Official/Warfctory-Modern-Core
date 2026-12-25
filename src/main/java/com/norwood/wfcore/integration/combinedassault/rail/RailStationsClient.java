package com.norwood.wfcore.integration.combinedassault.rail;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import com.wf.combinedassault.rail.station.client.ItemFall;
import com.wf.combinedassault.rail.station.client.LoadingVisual;
import com.wf.gemrender.asset.GemRenderModels;
import com.wf.gemrender.asset.ModelCache;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;

public final class RailStationsClient {

    private static final ModelCache.Handle<GemRenderGltfModel> LOADER = GemRenderModels.handle(WFCore.id("model/rail_loader.glb"));

    private RailStationsClient() {}

    @SuppressWarnings("unchecked")
    public static void init() {
        RailLoaderMachine.clientTick = machine -> ItemFall.tick(machine.loading(), (ClientLevel) machine.getLevel(), machine.middle());
        RailLoaderMachine.clientGone = machine -> ItemFall.end(machine.loading());
        SimpleBlockEntityVisualizer.builder((BlockEntityType<RailLoaderMachine>) RailStations.LOADER.getBlockEntityType())
                .factory(LoaderVisual::new).neverSkipVanillaRender().apply();
    }

    private static final class LoaderVisual extends LoadingVisual<RailLoaderMachine> {

        private LoaderVisual(VisualizationContext context, RailLoaderMachine machine, float partial) {
            super(context, machine, partial, LOADER);
        }

        @Override
        protected void shown(boolean shown) {
            if (shown) {
                RenderMaskManager.requestMask(pos, blockEntity::machinery);
            } else {
                RenderMaskManager.requestUnmask(pos);
            }
        }
    }
}
