package com.norwood.wfcore.power.client;

import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.power.engine.EngineContent;
import com.norwood.wfcore.power.engine.EngineMachine;
import com.norwood.wfcore.power.engine.PortableEngineMachine;
import com.norwood.wfcore.power.engine.client.EngineRenderer;
import com.norwood.wfcore.power.engine.client.PortableEngineRenderer;
import com.norwood.wfcore.power.gas_turbine.GasTurbineContent;
import com.norwood.wfcore.power.gas_turbine.GasTurbineBoilerMachine;
import com.norwood.wfcore.power.gas_turbine.GasTurbineMachine;
import com.norwood.wfcore.power.gas_turbine.client.GasTurbineRenderer;
import com.norwood.wfcore.power.gas_turbine.client.RecoveryBoilerRenderer;
import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.power.heat.BoilerMachine;
import com.norwood.wfcore.power.heat.HeatContent;
import com.norwood.wfcore.power.heat.LargeBlastFurnaceMachine;
import com.norwood.wfcore.power.heat.PrimitiveAlloyerMachine;
import com.norwood.wfcore.power.heat.StirlingContent;
import com.norwood.wfcore.power.heat.StirlingMachine;
import com.norwood.wfcore.power.heat.client.AlloyerRenderer;
import com.norwood.wfcore.power.heat.client.BlastRenderer;
import com.norwood.wfcore.power.heat.client.BoilerRenderer;
import com.norwood.wfcore.power.heat.client.StirlingRenderer;
import com.norwood.wfcore.power.steam_turbine.SteamTurbineContent;
import com.norwood.wfcore.power.steam_turbine.SteamTurbineMachine;
import com.norwood.wfcore.power.steam_turbine.client.SteamTurbineRenderer;

@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class PowerClient {

    private PowerClient() {}

    @SubscribeEvent
    @SuppressWarnings("unchecked")
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        HeatContent.BOILERS.values().forEach(boiler -> event.registerBlockEntityRenderer((BlockEntityType<BoilerMachine>) boiler.getBlockEntityType(),
                BoilerRenderer::new));
        event.registerBlockEntityRenderer((BlockEntityType<LargeBlastFurnaceMachine>) WFMachines.LARGE_BLAST_FURNACE.getBlockEntityType(),
                BlastRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<PrimitiveAlloyerMachine>) WFMachines.PRIMITIVE_ALLOYER.getBlockEntityType(),
                AlloyerRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<StirlingMachine>) StirlingContent.STIRLING.getBlockEntityType(),
                StirlingRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<EngineMachine>) EngineContent.ENGINE.getBlockEntityType(),
                EngineRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<EngineMachine>) EngineContent.SMALL.getBlockEntityType(),
                EngineRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<PortableEngineMachine>) EngineContent.PORTABLE_LV.getBlockEntityType(),
                PortableEngineRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<PortableEngineMachine>) EngineContent.PORTABLE_MV.getBlockEntityType(),
                PortableEngineRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<SteamTurbineMachine>) SteamTurbineContent.STEAM_TURBINE.getBlockEntityType(),
                SteamTurbineRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<SteamTurbineMachine>) SteamTurbineContent.SMALL.getBlockEntityType(),
                SteamTurbineRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<GasTurbineMachine>) GasTurbineContent.SMALL.getBlockEntityType(),
                GasTurbineRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<GasTurbineMachine>) GasTurbineContent.GAS_TURBINE.getBlockEntityType(),
                GasTurbineRenderer::new);
        event.registerBlockEntityRenderer((BlockEntityType<GasTurbineBoilerMachine>) GasTurbineContent.BOILER.getBlockEntityType(), RecoveryBoilerRenderer::new);
    }
}
