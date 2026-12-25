package com.norwood.wfcore.integration.combinedassault.rail;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.world.level.block.entity.BlockEntityType;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import com.wf.combinedassault.rail.station.Lifting;
import com.wf.combinedassault.rail.station.client.CraneVisual;
import com.wf.combinedassault.rail.station.client.HosingVisual;
import com.wf.combinedassault.rail.station.client.HungMissileRenderer;
import com.wf.combinedassault.rail.station.client.ItemFall;
import com.wf.combinedassault.rail.station.client.LoadingVisual;
import com.wf.combinedassault.rail.station.client.UnloadingVisual;
import com.wf.gemrender.asset.GemRenderModels;
import com.wf.gemrender.asset.ModelCache;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.render.GemRenderInstance;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;

public final class RailStationsClient {

    private static final ModelCache.Handle<GemRenderGltfModel> LOADER = GemRenderModels.handle(WFCore.id("model/rail_loader.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> UNLOADER = GemRenderModels.handle(WFCore.id("model/rail_unloader.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> FLUID = GemRenderModels.handle(WFCore.id("model/rail_fluid.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> NOZZLE = GemRenderModels.handle(WFCore.id("model/rail_nozzle.glb"));

    private static final ModelCache.Handle<GemRenderGltfModel> CRANE = GemRenderModels.handle(WFCore.id("model/rail_crane.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> CRANE_BAY = GemRenderModels.handle(WFCore.id("model/rail_crane_bay.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> CRANE_FIRST = GemRenderModels.handle(WFCore.id("model/rail_crane_first.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> CRANE_LAST = GemRenderModels.handle(WFCore.id("model/rail_crane_last.glb"));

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
        SimpleBlockEntityVisualizer.builder((BlockEntityType<RailCraneMachine>) RailStations.CRANE.getBlockEntityType())
                .factory(BridgeVisual::new).neverSkipVanillaRender().apply();
        BlockEntityRenderers.register((BlockEntityType<RailCraneMachine>) RailStations.CRANE.getBlockEntityType(), context -> new HungMissileRenderer<>());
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

    private static final class BridgeVisual extends CraneVisual<RailCraneMachine> {

        /** Ends, then a rail per bay. */
        private GemRenderInstance[] runway = {};

        private BridgeVisual(VisualizationContext context, RailCraneMachine machine, float partial) {
            super(context, machine, partial, CRANE);
        }

        @Override
        protected void items(float partial) {
            super.items(partial);
            int bays = blockEntity.lifting().bays();
            if (runway.length != 2 + bays) {
                dropRunway();
                runway = new GemRenderInstance[2 + bays];
            }
            runway[0] = still(runway[0], CRANE_FIRST, 0);
            runway[1] = still(runway[1], CRANE_LAST, (bays - 1) * Lifting.BAY);
            for (int bay = 0; bay < bays; bay++) {
                runway[2 + bay] = still(runway[2 + bay], CRANE_BAY, bay * Lifting.BAY);
            }
        }

        private void dropRunway() {
            for (GemRenderInstance part : runway) {
                if (part != null) {
                    part.delete();
                }
            }
            runway = new GemRenderInstance[0];
        }

        @Override
        protected void dropItems() {
            super.dropItems();
            dropRunway();
        }

        @Override
        protected void shown(boolean shown) {
            mask(blockEntity, shown);
        }
    }
}
