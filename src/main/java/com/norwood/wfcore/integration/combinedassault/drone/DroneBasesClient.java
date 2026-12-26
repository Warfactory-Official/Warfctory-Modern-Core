package com.norwood.wfcore.integration.combinedassault.drone;

import net.minecraft.core.BlockPos;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.GemRenderMachineVisual;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** tools/drone_base_models.py */
public final class DroneBasesClient {

    private static final MachineModel PORT = new MachineModel(WFCore.id("model/drone_port.glb"));
    private static final MachineModel DEPOT = new MachineModel(WFCore.id("model/construction_depot.glb"));

    private DroneBasesClient() {}

    @SuppressWarnings("unchecked")
    public static void init() {
        SimpleBlockEntityVisualizer.builder((BlockEntityType<DroneBaseMachine>) DroneBases.PORT.getBlockEntityType())
                .factory(GemRenderMachineVisual.of(PORT, new BlockPos(0, 4, 0))).neverSkipVanillaRender().apply();
        SimpleBlockEntityVisualizer.builder((BlockEntityType<DroneBaseMachine>) DroneBases.DEPOT.getBlockEntityType())
                .factory(GemRenderMachineVisual.of(DEPOT, new BlockPos(0, 1, 0))).neverSkipVanillaRender().apply();
    }
}
