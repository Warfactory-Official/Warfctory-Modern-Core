package com.norwood.wfcore.sensor.client;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

import com.norwood.wfcore.sensor.RadarStationMachine;
import com.wf.gemrender.gltf.NodeTable;

import org.joml.Matrix4f;

/** Places as in tools/radar_station_model.py. */
public class RadarStationRenderer extends StationRenderer<RadarStationMachine> {

    private static final float BEARING_Y = 10.5F, AXIS_Z = 3;

    public RadarStationRenderer(BlockEntityRendererProvider.Context context) {
        super("radar_station", RadarStationDisplay.INSTANCE);
    }

    @Override
    void pose(RadarStationMachine station, float partialTick, NodeTable nodes, Matrix4f[] palette) {
        float turn = (float) Math.toRadians(-station.turn(station.getLevel().getGameTime() + (double) partialTick));
        boolean lit = lampLit(station, partialTick);
        for (int slot = 0; slot < palette.length; slot++) {
            Matrix4f m = palette[slot].identity();
            String name = nodes.nodeName(slot);
            if (!name.equals("body")) {
                m.translation(0, BEARING_Y, AXIS_Z).rotateY(turn);
            }
            if (name.equals("lit") && !lit || name.equals("dark") && lit) {
                hide(m);
            }
        }
    }

    @Override
    public AABB getRenderBoundingBox(RadarStationMachine station) {
        return new AABB(station.getBlockPos()).inflate(10, 0, 10).expandTowards(0, 20, 0);
    }
}
