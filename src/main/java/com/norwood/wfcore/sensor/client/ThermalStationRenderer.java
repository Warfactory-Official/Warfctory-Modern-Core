package com.norwood.wfcore.sensor.client;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

import com.norwood.wfcore.sensor.ThermalStationMachine;
import com.wf.gemrender.gltf.NodeTable;

import org.joml.Matrix4f;

/** Places as in tools/thermal_station_model.py. */
public class ThermalStationRenderer extends StationRenderer<ThermalStationMachine> {

    private static final float AXIS_Y = 11.7F, AXIS_Z = 2, EYE_X = 2.45F, EYE_Z = -0.8F;

    public ThermalStationRenderer(BlockEntityRendererProvider.Context context) {
        super("thermal_station", ThermalDisplay.INSTANCE);
    }

    @Override
    void pose(ThermalStationMachine station, float partialTick, NodeTable nodes, Matrix4f[] palette) {
        station.aim(station.getLevel().getGameTime() + (double) partialTick);
        float yaw = (float) Math.toRadians(-station.getYaw()), pitch = (float) Math.toRadians(station.getPitch());
        boolean lit = lampLit(station, partialTick);
        for (int slot = 0; slot < palette.length; slot++) {
            Matrix4f m = palette[slot].identity();
            String name = nodes.nodeName(slot);
            if (name.equals("body")) {
                continue;
            }
            m.translation(0, AXIS_Y, AXIS_Z).rotateY(yaw);
            switch (name) {
                case "turret" -> {}
                case "lit", "dark" -> {
                    if (name.equals("lit") != lit) {
                        hide(m);
                    }
                }
                case "eyes" -> m.rotateX(pitch);
                default -> m.rotateX(pitch).translate(name.equals("lens0") ? -EYE_X : EYE_X, 0, EYE_Z).rotateX(QUARTER);
            }
        }
    }

    @Override
    public AABB getRenderBoundingBox(ThermalStationMachine station) {
        return new AABB(station.getBlockPos()).inflate(6, 0, 6).expandTowards(0, 14, 0);
    }
}
