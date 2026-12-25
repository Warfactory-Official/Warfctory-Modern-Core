package com.norwood.wfcore.integration.combinedassault.rail;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import com.wf.combinedassault.rail.station.client.HosingVisual;
import com.wf.combinedassault.rail.station.client.ItemFall;
import com.wf.combinedassault.rail.station.client.LoadingVisual;
import com.wf.combinedassault.rail.station.client.UnloadingVisual;
import com.wf.gemrender.asset.GemRenderModels;
import com.wf.gemrender.asset.ModelCache;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;

public final class RailStationsClient {

    private static final ModelCache.Handle<GemRenderGltfModel> LOADER = GemRenderModels.handle(WFCore.id("model/rail_loader.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> UNLOADER = GemRenderModels.handle(WFCore.id("model/rail_unloader.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> FLUID = GemRenderModels.handle(WFCore.id("model/rail_fluid.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> NOZZLE = GemRenderModels.handle(WFCore.id("model/rail_nozzle.glb"));

    private RailStationsClient() {}

    @SuppressWarnings("unchecked")
    public static void init() {
        RailStationMachine.clientTick = machine -> {
            ClientLevel level = (ClientLevel) machine.getLevel();
            if (machine instanceof RailLoaderMachine loader) {
                ItemFall.tick(loader.loading(), level, machine.middle());
            } else if (machine instanceof RailUnloaderMachine unloader) {
                ItemFall.tick(unloader.unloading(), level, machine.middle(), machine.lift());
            }
        };
        RailStationMachine.clientGone = machine -> {
            if (machine instanceof RailLoaderMachine loader) {
                ItemFall.end(loader.loading().fx);
            } else if (machine instanceof RailUnloaderMachine unloader) {
                ItemFall.end(unloader.unloading().fx);
            }
        };
        SimpleBlockEntityVisualizer.builder((BlockEntityType<RailLoaderMachine>) RailStations.LOADER.getBlockEntityType())
                .factory(LoaderVisual::new).neverSkipVanillaRender().apply();
        SimpleBlockEntityVisualizer.builder((BlockEntityType<RailUnloaderMachine>) RailStations.UNLOADER.getBlockEntityType())
                .factory(UnloaderVisual::new).neverSkipVanillaRender().apply();
        SimpleBlockEntityVisualizer.builder((BlockEntityType<RailFluidMachine>) RailStations.FLUID.getBlockEntityType())
                .factory(FluidVisual::new).neverSkipVanillaRender().apply();
    }

    private static void mask(RailStationMachine machine, boolean shown) {
        if (shown) {
            RenderMaskManager.requestMask(machine.getBlockPos(), machine::machinery);
        } else {
            RenderMaskManager.requestUnmask(machine.getBlockPos());
        }
    }

    private static final class LoaderVisual extends LoadingVisual<RailLoaderMachine> {

        private LoaderVisual(VisualizationContext context, RailLoaderMachine machine, float partial) {
            super(context, machine, partial, LOADER);
        }

        @Override
        protected void shown(boolean shown) {
            mask(blockEntity, shown);
        }
    }

    private static final class UnloaderVisual extends UnloadingVisual<RailUnloaderMachine> {

        private UnloaderVisual(VisualizationContext context, RailUnloaderMachine machine, float partial) {
            super(context, machine, partial, UNLOADER);
        }

        @Override
        protected void shown(boolean shown) {
            mask(blockEntity, shown);
        }
    }

    private static final class FluidVisual extends HosingVisual<RailFluidMachine> {

        private FluidVisual(VisualizationContext context, RailFluidMachine machine, float partial) {
            super(context, machine, partial, FLUID, NOZZLE);
        }

        @Override
        protected void shown(boolean shown) {
            mask(blockEntity, shown);
        }
    }
}
