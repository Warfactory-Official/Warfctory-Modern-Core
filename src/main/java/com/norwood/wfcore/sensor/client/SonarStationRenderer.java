package com.norwood.wfcore.sensor.client;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

import com.norwood.wfcore.sensor.SensorStationMachine.Status;
import com.norwood.wfcore.sensor.SonarStationMachine;
import com.wf.gemrender.gltf.NodeTable;

import org.joml.Matrix4f;

/** Places as in tools/sonar_station_model.py. */
public class SonarStationRenderer extends StationRenderer<SonarStationMachine> {

    private static final float AXIS_Z = 3, LIT_Y = 2.925F;
    /** Ticks the row stays bright, ticks the wave runs, and how wide it gets. */
    private static final float FLASH = 9, WAVE = 16, SPREAD = 0.55F;

    public SonarStationRenderer(BlockEntityRendererProvider.Context context) {
        super("sonar_station", SonarDisplay.INSTANCE);
    }

    @Override
    void pose(SonarStationMachine station, float partialTick, NodeTable nodes, Matrix4f[] palette) {
        float age = station.isPinging() ? station.getPingAge(partialTick) : SonarStationMachine.PING;
        String row = age < FLASH ? "lit" : station.getStatus() == Status.ONLINE || lampLit(station, partialTick) ? "dim" : "dark";
        for (int slot = 0; slot < palette.length; slot++) {
            Matrix4f m = palette[slot].identity();
            String name = nodes.nodeName(slot);
            switch (name) {
                case "lit", "dim", "dark" -> {
                    if (!name.equals(row)) {
                        hide(m);
                    }
                }
                case "wave" -> {
                    if (age < WAVE) {
                        float run = age / WAVE, out = 1 + SPREAD * run * (2 - run);
                        m.translation(0, LIT_Y, AXIS_Z).scale(out, 1 - run, out);
                    } else {
                        hide(m);
                    }
                }
                default -> {}
            }
        }
    }

    @Override
    public AABB getRenderBoundingBox(SonarStationMachine station) {
        return new AABB(station.getBlockPos()).inflate(7, 1, 7).expandTowards(0, 5, 0);
    }
}
