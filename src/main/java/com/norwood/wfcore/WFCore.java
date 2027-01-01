package com.norwood.wfcore;

import com.norwood.wfcore.gunworks.DieIngredient;
import com.norwood.wfcore.gunworks.PowderShape;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.wf.wflib.core.api.WFLibContent;
import com.wf.wflib.core.api.WFSystems;
import com.wf.wflib.resistance.api.BlockResistances;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.data.event.GatherDataEvent;

import com.gregtechceu.gtceu.api.data.chemical.material.event.PostMaterialEvent;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.fluids.FluidBuilder;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;
import com.gregtechceu.gtceu.api.registry.registrate.GTRegistrate;
import net.minecraft.network.codec.ByteBufCodecs;
import com.gregtechceu.gtceu.api.sync_system.data_transformers.ValueTransformers;

import com.norwood.wfcore.common.camera.ThirdPersonServer;
import com.norwood.wfcore.common.chat.ChatModeration;
import com.norwood.wfcore.common.compute.WFComputeScripts;
import com.norwood.wfcore.common.darkness.DarknessServerHandler;
import com.norwood.wfcore.common.data.WFContent;
import com.norwood.wfcore.common.data.WFDataComponents;
import com.norwood.wfcore.common.machine.ResearchUnitMachine;
import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.common.data.WFGunAlloys;
import com.norwood.wfcore.common.data.WFVehicleAlloys;
import com.norwood.wfcore.common.data.WFMaterials;
import com.norwood.wfcore.common.worldgen.transplant.VeinTransplant;
import com.norwood.wfcore.common.data.WFRecipeTypes;
import com.norwood.wfcore.common.data.VehicleFactoryRecipes;
import com.norwood.wfcore.common.data.WFOres;
import com.norwood.wfcore.common.deposit.DepositCommands;
import com.norwood.wfcore.common.deposit.WFDeposits;
import com.norwood.wfcore.common.fluid.CoolantRegistry;
import com.norwood.wfcore.common.loot.WFLootEvents;
import com.norwood.wfcore.common.maintenance.MaintenanceService;
import com.norwood.wfcore.common.particle.WFParticles;
import com.norwood.wfcore.common.recipe.WFRecipeTypeTweaks;
import com.norwood.wfcore.common.recipe.condition.WFRecipeConditions;
import com.norwood.wfcore.common.shader.ShaderServerHandler;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.common.tool.BoltGunConversions;
import com.norwood.wfcore.common.worldgen.DepositRetrofitHandler;
import com.norwood.wfcore.common.worldgen.WFFeatures;
import com.norwood.wfcore.integration.mineassault.SpaceSuitArmor;
import com.norwood.wfcore.integration.wflib.world.WorldPlugins;
import com.norwood.wfcore.common.worldgen.transplant.VeinBackfillCommand;
import com.norwood.wfcore.common.worldgen.transplant.VeinBackfillRunner;
import com.norwood.wfcore.integration.warforge.WarforgeIntegration;
import com.norwood.wfcore.integration.warforge.WarforgeFobGuard;
import com.norwood.wfcore.integration.wfweight.LogisticsRules;
import com.norwood.wfcore.client.title.TitleConfig;
import com.norwood.wfcore.config.WFCoreConfig;
import com.norwood.wfcore.integration.combinedassault.VehicleGate;
import com.norwood.wfcore.integration.dynamictrees.WfDynamicTrees;
import com.norwood.wfcore.wood.PyrolyseCharcoal;
import com.norwood.wfcore.integration.wflib.GasProtection;
import com.norwood.wfcore.radar.RadarCommands;
import com.norwood.wfcore.radar.RadarConfig;
import com.norwood.wfcore.radar.RadarRegistryHandler;
import com.norwood.wfcore.radar.Retrofitter;
import com.norwood.wfcore.radar.WFRadarScripts;
import com.norwood.wfcore.bombcore.BombConfig;
import com.norwood.wfcore.power.PowerContent;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.sensor.SensorConfig;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.concurrent.atomic.AtomicBoolean;

@Mod(WFCore.MOD_ID)
public class WFCore {

    public static final String MOD_ID = "wfcore";
    public static final boolean DEBUG = false;
    public static final Logger LOGGER = LogManager.getLogger();
    /**
     * GT 8.0.0 removed {@code GTRegistrate#registerRegistrate}: {@code create(modId)} looks up this mod's
     * event bus and registers its own listeners, so there is nothing left to call afterwards.
     */
    public static GTRegistrate WF_MACHINES = GTRegistrate.create(WFCore.MOD_ID);

    public WFCore(IEventBus modEventBus, ModContainer container) {
        VehicleGate.install();
        WFSystems.require(MOD_ID, "wflib:nvg");
        WFLibContent.nvg(MOD_ID, "nvg_gen1", "nvg_pvs7", "nvg_pvs14", "nvg_pvs31", "nvg_gpnvg18");
        WFLibContent.armor(WFCore.MOD_ID, "plate_carrier", "hazmat_suit", "combat_helmet");
        WFSystems.require(MOD_ID, "wflib:armor");
        WFSystems.require(MOD_ID, "wflib:mine");
        WFSystems.require(MOD_ID, "wflib:mist");
        WFSystems.require(MOD_ID, "wflib:carry");
        WFSystems.require(MOD_ID, "wflib:world");
        WFSystems.require(MOD_ID, "wflib:spacesuit");
        if (ModList.get().isLoaded("mineassault")) {
            SpaceSuitArmor.install();
        }
        WorldPlugins.install();
        GasProtection.install();
        WFLibContent.mines(WFCore.MOD_ID, "ap", "bounding", "claymore", "heat", "naval", "scatter_ap", "scatter_at", "dispenser_ap", "dispenser_at");
        // NeoForge-native TOML config. Registration + baking replace the old snakeyaml wfcore.yaml/radar.yaml.
        // ModLoadingContext is gone; the container is injected into the constructor instead.
        container.registerConfig(ModConfig.Type.COMMON, WFCoreConfig.SPEC, "wfcore/wfcore.toml");
        container.registerConfig(ModConfig.Type.COMMON, RadarConfig.SPEC, "wfcore/radar.toml");
        container.registerConfig(ModConfig.Type.COMMON, BombConfig.SPEC, "wfcore/bombs.toml");
        container.registerConfig(ModConfig.Type.SERVER, SensorConfig.SPEC, "wfcore/sensors.toml");
        container.registerConfig(ModConfig.Type.CLIENT, TitleConfig.SPEC, "wfcore/title-client.toml");
        modEventBus.addListener(this::onModConfig);

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::loadComplete);
        modEventBus.addListener(this::onGatherData);
        modEventBus.addListener(this::modifyMaterials);

        // GregTech 8.0.0's sync system resolves a field's transformer the first time it sees the type, so
        // wfcore's own @SaveField element types have to be registered before any machine is constructed.
        ValueTransformers.registerCodecTransformer(ResearchUnitMachine.Job.class, ResearchUnitMachine.Job.CODEC,
                ByteBufCodecs.fromCodecWithRegistries(ResearchUnitMachine.Job.CODEC));

        WFFeatures.init(modEventBus);
        WFParticles.PARTICLE_TYPES.register(modEventBus);
        WFDataComponents.DATA_COMPONENTS.register(modEventBus);
        WFSounds.SOUNDS.register(modEventBus);
        if (ModList.get().isLoaded("dynamictrees")) {
            WfDynamicTrees.install(modEventBus);
        }

        // Everything below is on the game bus. Note there is no `register(this)`: WFCore's own listeners
        // are all lambdas on the MOD bus above, so it has no @SubscribeEvent methods — and NeoForge 21.1
        // throws IllegalArgumentException on registering a listener object with none, where Forge quietly
        // accepted it.
        NeoForge.EVENT_BUS.register(new RadarRegistryHandler());
        NeoForge.EVENT_BUS.register(Retrofitter.INSTANCE);
        NeoForge.EVENT_BUS.register(RadarCommands.INSTANCE);
        NeoForge.EVENT_BUS.register(DepositCommands.INSTANCE);
        NeoForge.EVENT_BUS.register(VeinBackfillCommand.INSTANCE);
        NeoForge.EVENT_BUS.register(VeinBackfillRunner.INSTANCE);
        NeoForge.EVENT_BUS.register(DepositRetrofitHandler.INSTANCE);
        if (WarforgeIntegration.isLoaded()) {
            WarforgeFobGuard.install();
        }
        NeoForge.EVENT_BUS.register(new WFLootEvents());
        NeoForge.EVENT_BUS.register(DarknessServerHandler.INSTANCE);
        NeoForge.EVENT_BUS.register(ThirdPersonServer.INSTANCE);
        NeoForge.EVENT_BUS.register(ShaderServerHandler.INSTANCE);
        NeoForge.EVENT_BUS.register(ChatModeration.INSTANCE);
        NeoForge.EVENT_BUS.register(MaintenanceService.INSTANCE);

        // GT content declared at construction (ordering AFTER gtceu), like GT's own CommonProxy#init.
        WFMaterials.init();
        WFGunAlloys.init();
        WFVehicleAlloys.init();
        PowderShape.init();
        DieIngredient.init();
        WFOres.init();
        WFRecipeConditions.init();
        VehicleFactoryRecipes.init();
        WFRecipeTypes.init();
        VeinTransplant.registerLayer();
        WFMachines.init();
        WFContent.init();
    }

    /**
     * Create a ResourceLocation in the format "modid:path"
     *
     * @param path
     * @return ResourceLocation with the namespace of your mod
     */
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    /** Re-bakes cached config values whenever FML loads or reloads one of our TOML files. */
    private void onModConfig(final ModConfigEvent event) {
        ModConfig config = event.getConfig();
        if (config.getSpec() == WFCoreConfig.SPEC) {
            WFCoreConfig.bake();
        } else if (config.getSpec() == RadarConfig.SPEC) {
            RadarConfig.bake();
        }
    }



    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            DieIngredient.registerLookup();
            PyrolyseCharcoal.registerLookup();
            WFDeposits.registerDefaults();
            LOGGER.info("Deposits: {} type(s), {} node(s), {} region(s); worldgen enabled={} scatter={} rarity={} heal={}",
                    WFDeposits.all().size(), WFDeposits.nodeCount(), WFDeposits.regionCount(),
                    WFCoreConfig.isDepositWorldgenEnabled(),
                    WFCoreConfig.isDepositScatterEnabled(),
                    WFCoreConfig.getDepositWorldgenRarity(),
                    WFCoreConfig.isDepositHealEnabled());
            CoolantRegistry.register();
            LogisticsRules.install();
            ReactorContent.commonSetup();
            PowerContent.commonSetup();
            WFComputeScripts.apply();
            // Flush WFRadar KubeJS ops now that the block registry is frozen (machine enumeration is safe here).
            WFRadarScripts.apply();
            BoltGunConversions.apply();
            LOGGER.info("Bolt gun conversions: {} entry(ies)", BoltGunConversions.size());
            WFRecipeTypeTweaks.init();
        });
    }

    private void loadComplete(final FMLLoadCompleteEvent event) {
        if (BlockResistances.hasOverrides() && !WFSystems.enabled("resistance")) {
            throw new IllegalStateException("WFBlocks.setResistance needs wflib system 'resistance' (wflib/systems.toml)");
        }
    }

    /**
     * Force a clean JVM shutdown once data generation finishes. This event fires ONLY in the `runData`
     * run, so this listener never executes in the client/server. A dependency loaded into the data run
     * (a config file-watcher / an un-shut-down executor) leaves a non-daemon thread alive, so after
     * {@code DataGenerator#run()} returns the JVM can never reach a natural exit and {@code ./gradlew
     * runData} hangs forever even though every provider succeeded.
     *
     * <p>
     * GatherDataEvent is posted on the same thread that then runs the generator and returns, so joining
     * that thread from a daemon watchdog blocks until all output has been written; we then call
     * {@link System#exit} to terminate past the leaked thread. The exit code mirrors datagen success: an
     * uncaught exception on the generator thread (a failing provider) flips it to a non-zero code so the
     * build still fails loudly instead of being masked green.
     */
    private void onGatherData(final GatherDataEvent event) {
        final Thread datagenThread = Thread.currentThread();
        final AtomicBoolean failed = new AtomicBoolean();
        final Thread.UncaughtExceptionHandler prior = datagenThread.getUncaughtExceptionHandler();
        datagenThread.setUncaughtExceptionHandler((t, e) -> {
            failed.set(true);
            if (prior != null) {
                prior.uncaughtException(t, e);
            }
        });

        Thread watchdog = new Thread(() -> {
            try {
                datagenThread.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            int code = failed.get() ? 1 : 0;
            LOGGER.info("wfcore: datagen finished (exit {}); forcing JVM shutdown to bypass a leaked "
                    + "non-daemon thread from a dependency.", code);
            System.exit(code);
        }, "wfcore-datagen-exit");
        watchdog.setDaemon(true);
        watchdog.start();
    }

    /**
     * (Optional) Used to modify pre-existing materials from GregTech. This is the one material event that
     * survived 8.0.0 — it fires after every material is registered and before the registry freezes.
     */
    private void modifyMaterials(PostMaterialEvent event) {
        GTMaterials.Bronze.get().addFlags(MaterialFlags.GENERATE_RING);
        GTMaterials.NaturalGas.getProperty(PropertyKey.FLUID).enqueueRegistration(FluidStorageKeys.LIQUID,
                new FluidBuilder().temperature(111).color(0xBFD8E6));
    }
}
