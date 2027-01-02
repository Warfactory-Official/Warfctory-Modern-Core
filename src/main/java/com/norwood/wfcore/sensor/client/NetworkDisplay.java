package com.norwood.wfcore.sensor.client;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;

import com.norwood.wfcore.sensor.GridStationMachine.Status;
import com.norwood.wfcore.sensor.NetworkHubMachine;
import com.norwood.wfcore.sensor.NetworkStationMachine;
import com.norwood.wfcore.sensor.RelayMastMachine;
import com.wf.gemrender.ui.Canvas;

/** Nodes and their links from above, north up, scaled to the furthest. */
final class NetworkDisplay<T extends NetworkStationMachine> extends StationDisplay<T> {

    static final NetworkDisplay<RelayMastMachine> RELAY = new NetworkDisplay<>("relay_mast", RelayMastMachine.class, WIDTH, 26);
    static final NetworkDisplay<NetworkHubMachine> HUB = new NetworkDisplay<>("network_hub", NetworkHubMachine.class, 176, 31);

    private static final float Y = 48, LEAST = 200, HUB_SIZE = 3.2F, NODE = 2;
    private static final int PLATE = 0xFF0A1620, OFF = 0xFF0C1418, GRID = 0xFF17343F, RIM = 0xFF2A6476, LINE = 0xFF3E93A6, PULSE = 0xFFE6FBFF;
    private static final int HUB_RGB = 0xFFFFD060, LOST = 0xFFFF6A4C, LABEL = 0xFF7E929C, VALUE = 0xFFD6E6EA;
    /** Ticks a pulse takes along a link. */
    private static final int TRAVEL = 40;

    private final float middle, radius;

    private NetworkDisplay(String name, Class<T> type, int wide, float radius) {
        super(name, type, wide);
        this.radius = radius;
        middle = LEFT + radius + 1;
    }

    @Override
    void paint(Canvas canvas, T station, int colour) {
        boolean on = station.getStatus() == Status.ONLINE;
        canvas.disc(middle, Y, radius, on ? PLATE : OFF);
        canvas.ring(middle, Y, radius / 2, 0.6F, GRID);
        canvas.fill(middle - radius, Y - 0.3F, middle + radius, Y + 0.3F, GRID);
        canvas.fill(middle - 0.3F, Y - radius, middle + 0.3F, Y + radius, GRID);
        float furthest = on ? layout(canvas, station) : 0;
        canvas.ring(middle, Y, radius, 1.2F, on ? RIM : GRID);
        figures(canvas, station, on, furthest);
    }

    /** @return blocks to the furthest node */
    private float layout(Canvas canvas, T station) {
        int[] links = station.getLinks();
        int count = links.length / NetworkStationMachine.STRIDE;
        float furthest = 0;
        for (int i = 0; i < count; i++) {
            furthest = Math.max(furthest, Mth.sqrt((float) links[i * 3] * links[i * 3] + (float) links[i * 3 + 1] * links[i * 3 + 1]));
        }
        float scale = (radius - 4) / Math.max(LEAST, furthest);
        float passed = station.getLevel().getGameTime() % TRAVEL / (float) TRAVEL;
        for (int i = 0; i < count; i++) {
            int flags = links[i * 3 + 2], through = (flags >> 2) - 1;
            if ((flags & NetworkStationMachine.ONLINE) == 0) {
                continue;
            }
            float x = middle + links[i * 3] * scale, y = Y + links[i * 3 + 1] * scale;
            float toX = through < 0 ? middle : middle + links[through * 3] * scale, toY = through < 0 ? Y : Y + links[through * 3 + 1] * scale;
            canvas.line(x, y, toX, toY, 1, LINE);
            canvas.disc(Mth.lerp(passed, x, toX), Mth.lerp(passed, y, toY), 0.9F, PULSE);
        }
        for (int i = 0; i < count; i++) {
            node(canvas, middle + links[i * 3] * scale, Y + links[i * 3 + 1] * scale, links[i * 3 + 2]);
        }
        node(canvas, middle, Y, NetworkStationMachine.ONLINE | (station instanceof NetworkHubMachine ? NetworkStationMachine.ROOT : 0));
        return furthest;
    }

    private static void node(Canvas canvas, float x, float y, int flags) {
        if ((flags & NetworkStationMachine.ROOT) != 0) {
            canvas.fill(x - HUB_SIZE, y - HUB_SIZE, x + HUB_SIZE, y + HUB_SIZE, PLATE);
            canvas.fill(x - HUB_SIZE + 1, y - HUB_SIZE + 1, x + HUB_SIZE - 1, y + HUB_SIZE - 1, HUB_RGB);
        } else {
            canvas.disc(x, y, NODE + 1, PLATE);
            canvas.disc(x, y, NODE, (flags & NetworkStationMachine.ONLINE) != 0 ? GOOD : LOST);
        }
    }

    private void figures(Canvas canvas, T station, boolean on, float furthest) {
        float x = middle + radius + 6;
        if (station instanceof NetworkHubMachine) {
            row(canvas, x, 22, "nodes", on ? station.getCarried() + " / " + station.getKnown() : "-");
            row(canvas, x, 36, "furthest", on ? metres(furthest) : "-");
            row(canvas, x, 50, "reach", metres((float) station.getRange()));
            row(canvas, x, 64, "power", station.getDraw() + " EU/t");
        } else {
            column(canvas, x, 20, "reach", metres((float) station.getRange()));
            column(canvas, x, 41, "power", station.getDraw() + " EU");
            column(canvas, x, 62, "behind", on ? Integer.toString(station.getCarried()) : "-");
        }
    }

    private void row(Canvas canvas, float x, float y, String key, String value) {
        canvas.text(I18n.get("wfcore.sensor.net." + key), x, y, LABEL, false);
        canvas.textRight(value, right, y, VALUE, false);
    }

    private static void column(Canvas canvas, float x, float y, String key, String value) {
        canvas.text(I18n.get("wfcore.sensor.net." + key), x, y, LABEL, false);
        canvas.text(value, x, y + 9, VALUE, false);
    }

    private static String metres(float blocks) {
        return blocks < 1000 ? Math.round(blocks) + " m" : "%.1f km".formatted(blocks / 1000);
    }
}
