package com.norwood.wfcore.sensor.client;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

import com.norwood.wfcore.client.render.gltf.DriveBelt;
import com.norwood.wfcore.sensor.SeismicStationMachine;
import com.wf.gemrender.gltf.NodeTable;

import org.joml.Matrix4f;

/** Places as in tools/seismic_station_model.py. */
public class SeismicStationRenderer extends StationRenderer<SeismicStationMachine> {

    private static final DriveBelt BELT = new DriveBelt("seismic_belt", 1.0195F);
    private static final float BORE_X = 2, BORE_Z = 1;
    private static final float CROWN_X = 1.58F, CROWN_Y = 4.6F, CROWN_R = 0.42F;
    private static final float DRUM_X = -1.6F, DRUM_Y = 1.15F, DRUM_Z = 0.5F, DRUM_R = 0.62F, TRAVERSE = 0.42F, WRAP = 1 / 8F;
    private static final float BELT_Z = -0.455F, PULLEY_R = 0.4F;
    private static final float PINION_X = -3.05F, PINION_Y = 0.57F, PINION_R = 0.19F;
    private static final float HUNG = 3.95F, TRAVEL = 5.6F, FOLDED = 0.5F;

    public SeismicStationRenderer(BlockEntityRendererProvider.Context context) {
        super("seismic_station", SeismicDisplay.INSTANCE, WallScreen.LEFT);
    }

    @Override
    void pose(SeismicStationMachine station, float partialTick, NodeTable nodes, Matrix4f[] palette) {
        float out = station.getDepth(partialTick) * TRAVEL, grip = station.getGrip(partialTick);
        float drum = out / DRUM_R, laid = drum * WRAP / (float) (2 * Math.PI);
        float hang = HUNG - out;
        float ropeZ = DRUM_Z + TRAVERSE - Math.abs((TRAVERSE + laid) % (4 * TRAVERSE) - 2 * TRAVERSE);
        boolean lit = lampLit(station, partialTick);
        for (int slot = 0; slot < palette.length; slot++) {
            Matrix4f m = palette[slot].identity();
            String name = nodes.nodeName(slot);
            switch (name) {
                case "body" -> {}
                case "drum", "flange_front", "flange_back", "axle" -> m.translation(DRUM_X, DRUM_Y, DRUM_Z).rotateX(QUARTER).rotateY(drum);
                case "pulley" -> m.translation(DRUM_X, DRUM_Y, BELT_Z).rotateX(QUARTER).rotateY(drum);
                case "pinion" -> m.translation(PINION_X, PINION_Y, BELT_Z).rotateX(QUARTER).rotateY(drum * PULLEY_R / PINION_R);
                case "motor" -> m.translation(PINION_X, PINION_Y, 0.3F).rotateX(QUARTER);
                case "crown" -> m.translation(CROWN_X, CROWN_Y, BORE_Z).rotateX(QUARTER).rotateY(out / CROWN_R);
                case "fleet" -> strand(m, DRUM_X + 0.45F, DRUM_Y + 0.43F, ropeZ, CROWN_X - 0.3F, CROWN_Y + 0.29F, BORE_Z);
                case "rope" -> m.translation(BORE_X, hang, BORE_Z).scale(1, CROWN_Y - hang, 1);
                case "probe" -> m.translation(BORE_X, hang, BORE_Z);
                case "lit", "dark" -> {
                    if (name.equals("lit") == lit) {
                        m.translation(BORE_X, hang, BORE_Z);
                    } else {
                        hide(m);
                    }
                }
                default -> m.translation(BORE_X, hang, BORE_Z).rotateY((float) (Math.PI * 2 / 3) * (name.charAt(3) - '0'))
                        .scale(FOLDED + (1 - FOLDED) * grip, 1, 1);
            }
        }
    }

    @Override
    void more(SeismicStationMachine station, float partialTick, Matrix4f at, int light) {
        BELT.draw(at, -station.getDepth(partialTick) * TRAVEL / DRUM_R * PULLEY_R, light);
    }

    /** Up the unit rope from one end to the other. */
    private static void strand(Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float flat = (float) Math.sqrt(dx * dx + dy * dy), length = (float) Math.sqrt(flat * flat + dz * dz);
        m.translation(x0, y0, z0).rotateZ((float) -Math.atan2(dx, dy)).rotateX((float) Math.atan2(dz, flat)).scale(1, length, 1);
    }

    @Override
    public AABB getRenderBoundingBox(SeismicStationMachine station) {
        return new AABB(station.getBlockPos()).inflate(4, 6, 4);
    }
}
