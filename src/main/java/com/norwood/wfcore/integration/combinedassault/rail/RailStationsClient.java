package com.norwood.wfcore.integration.combinedassault.rail;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import com.wf.combinedassault.rail.station.Lifting;
import com.wf.combinedassault.rail.station.client.ChargingLook;
import com.wf.combinedassault.rail.station.client.CraneLook;
import com.wf.combinedassault.rail.station.StationMachine;
import com.wf.combinedassault.rail.station.client.HoistingLook;
import com.wf.combinedassault.rail.station.client.HosingLook;
import com.wf.combinedassault.rail.station.client.HungMissileRenderer;
import com.wf.combinedassault.rail.station.client.ItemFall;
import com.wf.combinedassault.rail.station.client.LoadingLook;
import com.wf.combinedassault.rail.station.client.MendingFx;
import com.wf.combinedassault.rail.station.client.Stage;
import com.wf.combinedassault.rail.station.client.StationAudio;
import com.wf.combinedassault.rail.station.client.StationLook;
import com.wf.combinedassault.rail.station.client.StationRenderer;
import com.wf.combinedassault.rail.station.client.StationVisual;
import com.wf.combinedassault.rail.station.client.UnloadingLook;
import com.wf.gemrender.asset.GemRenderModels;
import com.wf.gemrender.asset.ModelCache;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;

import java.util.function.Function;
import java.util.function.Supplier;

public final class RailStationsClient {

    private static final ModelCache.Handle<GemRenderGltfModel> LOADER = GemRenderModels.handle(WFCore.id("model/rail_loader.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> UNLOADER = GemRenderModels.handle(WFCore.id("model/rail_unloader.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> FLUID = GemRenderModels.handle(WFCore.id("model/rail_fluid.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> NOZZLE = GemRenderModels.handle(WFCore.id("model/rail_nozzle.glb"));

    private static final ModelCache.Handle<GemRenderGltfModel> CHARGER = GemRenderModels.handle(WFCore.id("model/rail_charger.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> CRANE = GemRenderModels.handle(WFCore.id("model/rail_crane.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> CRANE_BAY = GemRenderModels.handle(WFCore.id("model/rail_crane_bay.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> CRANE_FIRST = GemRenderModels.handle(WFCore.id("model/rail_crane_first.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> CRANE_LAST = GemRenderModels.handle(WFCore.id("model/rail_crane_last.glb"));

    private static final ModelCache.Handle<GemRenderGltfModel> SHOP = GemRenderModels.handle(WFCore.id("model/rail_shop.glb"));
    private static final ModelCache.Handle<GemRenderGltfModel> HOIST = GemRenderModels.handle(WFCore.id("model/rail_hoist.glb"));

    private RailStationsClient() {}

    @SuppressWarnings("unchecked")
    public static void init() {
        RailStationMachine.clientTick = machine -> {
            ClientLevel level = (ClientLevel) machine.getLevel();
            StationAudio.tick(machine);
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
            RenderMaskManager.requestUnmask(machine.getBlockPos());
        };
        show((BlockEntityType<RailLoaderMachine>) RailStations.LOADER.getBlockEntityType(), Loader::new, StationRenderer::new);
        show((BlockEntityType<RailUnloaderMachine>) RailStations.UNLOADER.getBlockEntityType(), Unloader::new, StationRenderer::new);
        show((BlockEntityType<RailFluidMachine>) RailStations.FLUID.getBlockEntityType(), Fluid::new, StationRenderer::new);
        show((BlockEntityType<RailChargerMachine>) RailStations.CHARGER.getBlockEntityType(), Charger::new, StationRenderer::new);
        show((BlockEntityType<RailCraneMachine>) RailStations.CRANE.getBlockEntityType(), Crane::new, HungMissileRenderer::new);
        RailShopMachine.clientTick = shop -> {
            ClientLevel level = (ClientLevel) shop.getLevel();
            StationAudio.tick(shop);
            MendingFx.tick(shop, level);
            RailShopRenderer.tick(shop, level);
        };
        RailShopMachine.clientGone = shop -> {
            RailShopRenderer.end(shop);
            RenderMaskManager.requestUnmask(shop.getBlockPos());
        };
        show((BlockEntityType<RailShopMachine>) RailStations.SHOP.getBlockEntityType(), Shop::new, RailShopRenderer::new);
    }

    private static <T extends BlockEntity & StationMachine> void show(BlockEntityType<T> type, Supplier<StationLook<T>> look,
                                                              Function<Supplier<StationLook<T>>, BlockEntityRenderer<T>> renderer) {
        SimpleBlockEntityVisualizer.builder(type)
                .factory((context, machine, partial) -> new StationVisual<>(context, machine, partial, look.get())).neverSkipVanillaRender().apply();
        BlockEntityRenderers.register(type, context -> renderer.apply(look));
    }

    private static void mask(RailStationMachine machine, boolean shown) {
        if (shown) {
            RenderMaskManager.requestMask(machine.getBlockPos(), machine::machinery);
        } else {
            RenderMaskManager.requestUnmask(machine.getBlockPos());
        }
    }

    private static final class Shop extends HoistingLook<RailShopMachine> {

        private Shop() {
            super(SHOP, HOIST);
        }

        @Override
        protected void shown(RailShopMachine machine, boolean shown) {
            if (shown) {
                RenderMaskManager.requestMask(machine.getBlockPos(), machine::machinery);
            } else {
                RenderMaskManager.requestUnmask(machine.getBlockPos());
            }
        }
    }

    private static final class Loader extends LoadingLook<RailLoaderMachine> {

        private Loader() {
            super(LOADER);
        }

        @Override
        protected void shown(RailLoaderMachine machine, boolean shown) {
            mask(machine, shown);
        }
    }

    private static final class Unloader extends UnloadingLook<RailUnloaderMachine> {

        private Unloader() {
            super(UNLOADER);
        }

        @Override
        protected void shown(RailUnloaderMachine machine, boolean shown) {
            mask(machine, shown);
        }
    }

    private static final class Fluid extends HosingLook<RailFluidMachine> {

        private Fluid() {
            super(FLUID, NOZZLE);
        }

        @Override
        protected void shown(RailFluidMachine machine, boolean shown) {
            mask(machine, shown);
        }
    }

    private static final class Charger extends ChargingLook<RailChargerMachine> {

        private Charger() {
            super(CHARGER);
        }

        @Override
        protected void shown(RailChargerMachine machine, boolean shown) {
            mask(machine, shown);
        }
    }

    private static final class Crane extends CraneLook<RailCraneMachine> {

        private Crane() {
            super(CRANE);
        }

        @Override
        protected void shown(RailCraneMachine machine, boolean shown) {
            mask(machine, shown);
        }

        /** Runway: its ends, then a rail per bay. */
        @Override
        protected void items(RailCraneMachine machine, Stage stage, float partial, int light) {
            super.items(machine, stage, partial, light);
            int bays = machine.lifting().bays();
            still(machine, stage, CRANE_FIRST, 0);
            still(machine, stage, CRANE_LAST, (bays - 1) * Lifting.BAY);
            for (int bay = 0; bay < bays; bay++) {
                still(machine, stage, CRANE_BAY, bay * Lifting.BAY);
            }
        }
    }
}
