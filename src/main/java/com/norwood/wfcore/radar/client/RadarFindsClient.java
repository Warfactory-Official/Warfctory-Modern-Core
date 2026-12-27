package com.norwood.wfcore.radar.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.radar.RadarFinds;
import com.wf.wflib.map.api.client.MapPoint;
import com.wf.wflib.map.api.client.MapShape;
import com.wf.wflib.map.api.client.MapStyle;
import com.wf.wflib.map.api.client.WFMaps;

import java.util.ArrayList;
import java.util.List;

/** Received finds as circles on the PDA map. */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class RadarFindsClient {

    private static final String LAYER = "wfcore:radar_finds";
    private static final String GROUP = "WF Radar";
    private static final int EXACT_COLOUR = 0xE05040;
    private static final int ROUGH_COLOUR = 0xE09030;
    private static final int CORNERS = 32;

    private static List<RadarFinds.Shown> finds = List.of();

    private RadarFindsClient() {}

    public static List<RadarFinds.Shown> finds() {
        return finds;
    }

    public static void accept(List<RadarFinds.Shown> received) {
        finds = List.copyOf(received);
        publish();
    }

    /** Current dimension only. */
    private static void publish() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        ResourceKey<Level> here = mc.level.dimension();
        List<MapShape> shapes = new ArrayList<>();
        for (RadarFinds.Shown find : finds) {
            if (find.dimension().equals(here)) {
                shapes.add(circle(find.area(), mc.level.getSeaLevel()));
            }
        }
        WFMaps.publish(LAYER, here, shapes);
    }

    private static MapShape circle(RadarFinds.Area area, int y) {
        List<MapPoint> outline = new ArrayList<>(CORNERS);
        for (int i = 0; i < CORNERS; i++) {
            double angle = Math.PI * 2 * i / CORNERS;
            outline.add(new MapPoint(area.x() + Math.cos(angle) * area.radius(),
                    area.z() + Math.sin(angle) * area.radius()));
        }
        int colour = area.rough() ? ROUGH_COLOUR : EXACT_COLOUR;
        String label = area.rough() ? I18n.get("wfcore.map.deep_find") :
                I18n.get("wfcore.map.radar_find", area.value(), area.players());
        return new MapShape.Area(outline, y, new MapStyle(colour, 0.9f, 2f, colour, 0.18f),
                MapShape.Look.of(GROUP, 30).title(label).label(label, colour));
    }

    @SubscribeEvent
    static void onLoggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        finds = List.of();
        WFMaps.clear(LAYER);
    }

    @SubscribeEvent
    static void onRespawn(ClientPlayerNetworkEvent.Clone event) {
        publish();
    }
}
