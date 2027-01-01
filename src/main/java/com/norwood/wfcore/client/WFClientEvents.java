package com.norwood.wfcore.client;

import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.norwood.wfcore.power.engine.EngineContent;
import com.norwood.wfcore.power.engine.EngineControls;
import com.norwood.wfcore.power.engine.EngineCylinderItem;
import com.norwood.wfcore.power.heat.StirlingControls;
import com.norwood.wfcore.power.turbine.RotorControls;
import com.norwood.wfcore.power.turbine.client.RotorItems;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.norwood.wfcore.integration.combinedassault.drone.DroneBases;
import com.norwood.wfcore.integration.combinedassault.drone.DroneBasesClient;
import com.norwood.wfcore.integration.combinedassault.drone.DroneScreenRenderer;
import com.norwood.wfcore.integration.combinedassault.rail.RailStations;
import com.norwood.wfcore.integration.combinedassault.rail.RailStationsClient;
import com.norwood.wfcore.integration.combinedassault.rocket.hall.RocketHall;
import com.norwood.wfcore.integration.combinedassault.rocket.hall.RocketHallMachine;
import com.norwood.wfcore.integration.combinedassault.rocket.hall.RocketHallRenderer;
import com.norwood.wfcore.integration.combinedassault.rocket.pad.RocketMastRenderer;
import com.norwood.wfcore.integration.combinedassault.rocket.pad.RocketPad;
import com.norwood.wfcore.integration.combinedassault.rocket.pad.RocketPadMachine;
import com.norwood.wfcore.integration.combinedassault.rocket.pad.RocketPadRenderer;
import com.norwood.wfcore.integration.combinedassault.rocket.pad.RocketTowerMachine;
import com.norwood.wfcore.integration.combinedassault.rocket.pad.RocketTowerRenderer;
import com.norwood.wfcore.common.rank.PlayerRankUtil;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.api.distmarker.Dist;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.gunworks.AmmoPressMachine;
import com.norwood.wfcore.gunworks.BasicMillMachine;
import com.norwood.wfcore.gunworks.GunTableMachine;
import com.norwood.wfcore.gunworks.PrecisionMillMachine;
import com.norwood.wfcore.gunworks.StampingPressMachine;
import com.norwood.wfcore.gunworks.MagazinePackerMachine;
import com.norwood.wfcore.gunworks.client.AmmoPressRenderer;
import com.norwood.wfcore.gunworks.client.BasicMillRenderer;
import com.norwood.wfcore.gunworks.client.GunTableRenderer;
import com.norwood.wfcore.gunworks.client.PrecisionMillRenderer;
import com.norwood.wfcore.gunworks.client.StampingPressRenderer;
import com.norwood.wfcore.gunworks.client.MagazinePackerRenderer;
import com.norwood.wfcore.client.particle.BlockDebrisParticle;
import com.norwood.wfcore.client.particle.SmokePlumeParticle;
import com.norwood.wfcore.client.particle.SteamPlumeParticle;
import com.norwood.wfcore.client.render.DepositBlockEntityRenderer;
import com.norwood.wfcore.client.render.FoundryCastingRenderer;
import com.norwood.wfcore.client.render.MissileLauncherRenderer;
import com.norwood.wfcore.client.render.assembly.AssemblyLines;
import com.norwood.wfcore.client.render.gltf.GemRenderMachineVisual;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.common.machine.MissileLauncherMachine;
import com.norwood.wfcore.common.particle.WFParticles;
import com.norwood.wfcore.integration.combinedassault.VehicleGate;
import com.norwood.wfcore.rack.RackProbe;
import com.norwood.wfcore.rack.ServerRackMachine;
import com.norwood.wfcore.rack.client.ServerRackRenderer;
import com.norwood.wfcore.common.machine.DeepScannerMachine;
import com.norwood.wfcore.common.machine.RadarMachine;
import com.norwood.wfcore.radar.client.DeepScannerRenderer;
import com.norwood.wfcore.radar.client.RadarRenderer;
import com.norwood.wfcore.sensor.SeismicStationMachine;
import com.norwood.wfcore.sensor.SonarStationMachine;
import com.norwood.wfcore.sensor.RadarStationMachine;
import com.norwood.wfcore.sensor.ThermalStationMachine;
import com.norwood.wfcore.sensor.client.SeismicStationRenderer;
import com.norwood.wfcore.sensor.client.RadarStationRenderer;
import com.norwood.wfcore.reactor.RodControls;
import com.norwood.wfcore.reactor.ScramControls;
import com.norwood.wfcore.reactor.pile.PileControls;
import com.norwood.wfcore.reactor.research.ResearchReactorControls;
import com.norwood.wfcore.reactor.zirnox.ZirnoxControls;
import com.norwood.wfcore.sensor.client.SensorProbe;
import com.norwood.wfcore.sensor.client.SonarStationRenderer;
import com.norwood.wfcore.sensor.client.ThermalStationRenderer;

@EventBusSubscriber(modid = WFCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class WFClientEvents {

    // Declaring these in static fields is the whole of the registration: GemRender treats a declared
    // handle as an asset it must import, and does the import at the end of a resource reload on the
    // render thread. Nothing is loaded here, and nothing is loaded by whichever visual asks first.

    /** Shared drilling-rig model; states {@code idle}/{@code running} driven by the drill rig machine. */
    public static final MachineModel DRILL_RIG_MODEL = new MachineModel(WFCore.id("model/drill_rig.glb"));

    /** Shared research-unit model; every research unit visual reuses the same imported asset. */
    public static final MachineModel RESEARCH_MODEL = new MachineModel(WFCore.id("model/research_lab.glb"));

    /** tools/engine_models.py; vehicle factories and the engine items. */
    public static final MachineModel ENGINE_MODEL = new MachineModel(WFCore.id("model/assembly_engine.glb"));
    public static final MachineModel ENGINE_TANK_MODEL = new MachineModel(WFCore.id("model/assembly_engine_tank.glb"));

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        PlayerRankUtil.init();

        // The animated machines are drawn by Flywheel visuals rather than block entity renderers, so
        // they are registered here instead of in RegisterRenderers. neverSkipVanillaRender because the
        // model is an addition to the machine block, not a replacement for it — the structure blocks it
        // covers are hidden through the render mask instead.
        event.enqueueWork(() -> {
            if (VehicleGate.isLoaded()) {
                AssemblyLines.install();
            }
            visualize(WFMachines.DRILL_RIG.getBlockEntityType(),
                    GemRenderMachineVisual.of(DRILL_RIG_MODEL, new BlockPos(0, -2, 1)));
            visualize(WFMachines.RESEARCH_UNIT.getBlockEntityType(),
                    GemRenderMachineVisual.of(RESEARCH_MODEL, new BlockPos(0, 6, 4)));
            visualize(WFMachines.SERVER_RACK.getBlockEntityType(),
                    GemRenderMachineVisual.of(ServerRackRenderer.CABINET, new BlockPos(0, 0, -1), new BlockPos(0, 1, 0)));
            StampingPressRenderer.registerDieIcons();
            ItemProperties.register(EngineContent.CYLINDER.get(), WFCore.id("cylinder"),
                    (stack, level, entity, seed) -> EngineCylinderItem.texture(stack));
            RackProbe.registerClient();
            ZirnoxControls.registerClient();
            RodControls.registerClient();
            ScramControls.registerClient();
            PileControls.registerClient();
            ResearchReactorControls.registerClient();
            EngineControls.registerClient();
            RotorControls.registerClient();
            StirlingControls.registerClient();
            RotorItems.registerModels();
            SensorProbe.register();
            if (RailStations.isLoaded()) {
                RailStationsClient.init();
                DroneBasesClient.init();
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static <T extends MetaMachine> void visualize(BlockEntityType<?> type,
                                                          SimpleBlockEntityVisualizer.Factory<T> factory) {
        SimpleBlockEntityVisualizer.builder((BlockEntityType<T>) type)
                .factory(factory)
                .neverSkipVanillaRender()
                .apply();
    }

    @SuppressWarnings("unchecked")
    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(
                (BlockEntityType<MissileLauncherMachine>) WFMachines.MISSILE_LAUNCHER.getBlockEntityType(),
                MissileLauncherRenderer::new);
        event.registerBlockEntityRenderer(
                (BlockEntityType<ServerRackMachine>) WFMachines.SERVER_RACK.getBlockEntityType(),
                ServerRackRenderer::new);
        event.registerBlockEntityRenderer(
                (BlockEntityType<RadarMachine>) WFMachines.RADAR.getBlockEntityType(),
                RadarRenderer::new);
        event.registerBlockEntityRenderer(
                (BlockEntityType<DeepScannerMachine>) WFMachines.SEISMIC_RADAR.getBlockEntityType(),
                DeepScannerRenderer::new);
        if (RocketHall.HALL != null) {
            event.registerBlockEntityRenderer((BlockEntityType<RocketHallMachine>) RocketHall.HALL.getBlockEntityType(), RocketHallRenderer::new);
        }
        if (RocketPad.PAD != null) {
            event.registerBlockEntityRenderer((BlockEntityType<RocketPadMachine>) RocketPad.PAD.getBlockEntityType(), RocketPadRenderer::new);
            event.registerBlockEntityRenderer((BlockEntityType<RocketTowerMachine>) RocketPad.TOWER.getBlockEntityType(), RocketTowerRenderer::new);
            event.registerBlockEntityRenderer((BlockEntityType<MultiblockControllerMachine>) RocketPad.MAST.getBlockEntityType(), RocketMastRenderer::new);
        }
        event.registerBlockEntityRenderer(
                (BlockEntityType<SeismicStationMachine>) WFMachines.SEISMIC_STATION.getBlockEntityType(),
                SeismicStationRenderer::new);
        event.registerBlockEntityRenderer(
                (BlockEntityType<ThermalStationMachine>) WFMachines.THERMAL_STATION.getBlockEntityType(),
                ThermalStationRenderer::new);
        event.registerBlockEntityRenderer(
                (BlockEntityType<SonarStationMachine>) WFMachines.SONAR_STATION.getBlockEntityType(),
                SonarStationRenderer::new);
        event.registerBlockEntityRenderer(
                (BlockEntityType<RadarStationMachine>) WFMachines.RADAR_STATION.getBlockEntityType(),
                RadarStationRenderer::new);
        event.registerBlockEntityRenderer(
                (BlockEntityType<BasicMillMachine>) WFMachines.BASIC_MILL.getBlockEntityType(),
                BasicMillRenderer::new);
        event.registerBlockEntityRenderer(
                (BlockEntityType<MagazinePackerMachine>) WFMachines.MAGAZINE_PACKER.getBlockEntityType(),
                MagazinePackerRenderer::new);
        event.registerBlockEntityRenderer(
                (BlockEntityType<StampingPressMachine>) WFMachines.STAMPING_PRESS.getBlockEntityType(),
                StampingPressRenderer::new);
        event.registerBlockEntityRenderer(
                (BlockEntityType<PrecisionMillMachine>) WFMachines.PRECISION_MILL.getBlockEntityType(),
                PrecisionMillRenderer::new);
        event.registerBlockEntityRenderer(
                (BlockEntityType<GunTableMachine>) WFMachines.GUN_TABLE.getBlockEntityType(),
                GunTableRenderer::new);
        event.registerBlockEntityRenderer(
                (BlockEntityType<AmmoPressMachine>) WFMachines.AMMO_PRESS.getBlockEntityType(),
                AmmoPressRenderer::new);
        event.registerBlockEntityRenderer(WFBlocks.DEPOSIT_BE.get(), DepositBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(WFBlocks.FOUNDRY_CASTING_BE.get(), FoundryCastingRenderer::new);
        if (RailStations.isLoaded()) {
            event.registerBlockEntityRenderer(DroneBases.SCREEN_BE.get(), DroneScreenRenderer::new);
        }
    }

    @SubscribeEvent
    public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        if (VehicleGate.isLoaded()) {
            event.registerReloadListener((ResourceManagerReloadListener) manager -> AssemblyLines.clear());
        }
    }

    @SubscribeEvent
    public static void onRegisterParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpecial(WFParticles.BLOCK_DEBRIS.get(), new BlockDebrisParticle.Provider());
        event.registerSpriteSet(WFParticles.SMOKE_PLUME.get(), SmokePlumeParticle.Provider::new);
        event.registerSpriteSet(WFParticles.STRANDCASTER_STEAM.get(),
                SteamPlumeParticle.Provider::new);
    }
}
