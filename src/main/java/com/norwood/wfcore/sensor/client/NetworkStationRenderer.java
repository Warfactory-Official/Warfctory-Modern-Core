package com.norwood.wfcore.sensor.client;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

import com.norwood.wfcore.sensor.NetworkHubMachine;
import com.norwood.wfcore.sensor.NetworkStationMachine;
import com.norwood.wfcore.sensor.RelayMastMachine;
import com.wf.gemrender.gltf.NodeTable;

import org.joml.Matrix4f;

/** Places as in tools/network_models.py. */
public final class NetworkStationRenderer<T extends NetworkStationMachine> extends StationRenderer<T> {

    private final int height;

    private NetworkStationRenderer(String model, StationDisplay<T> display, int height) {
        super(model, display);
        this.height = height;
    }

    public static NetworkStationRenderer<RelayMastMachine> relay(BlockEntityRendererProvider.Context context) {
        return new NetworkStationRenderer<>("relay_mast", NetworkDisplay.RELAY, 24);
    }

    public static NetworkStationRenderer<NetworkHubMachine> hub(BlockEntityRendererProvider.Context context) {
        return new NetworkStationRenderer<>("network_hub", NetworkDisplay.HUB, 21);
    }

    @Override
    void pose(T station, float partialTick, NodeTable nodes, Matrix4f[] palette) {
        String unseen = lampLit(station, partialTick) ? "dark" : "lit";
        for (int slot = 0; slot < palette.length; slot++) {
            palette[slot].identity();
            if (nodes.nodeName(slot).equals(unseen)) {
                hide(palette[slot]);
            }
        }
    }

    @Override
    public AABB getRenderBoundingBox(T station) {
        return new AABB(station.getBlockPos()).inflate(11, 2, 11).expandTowards(0, height, 0);
    }
}
