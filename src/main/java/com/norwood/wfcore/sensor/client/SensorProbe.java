package com.norwood.wfcore.sensor.client;

import java.util.List;
import java.util.Locale;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.sensor.GridStationMachine.Status;
import com.norwood.wfcore.sensor.NetworkHubMachine;
import com.norwood.wfcore.sensor.NetworkStationMachine;
import com.norwood.wfcore.sensor.RadarStationMachine;
import com.norwood.wfcore.sensor.RelayMastMachine;
import com.norwood.wfcore.sensor.SeismicStationMachine;
import com.norwood.wfcore.sensor.GridStationMachine;
import com.norwood.wfcore.sensor.SonarStationMachine;
import com.norwood.wfcore.sensor.ThermalStationMachine;
import com.wf.wflib.probe.api.ProbeAction;
import com.wf.wflib.probe.api.ProbeContext;
import com.wf.wflib.probe.api.ProbeInfo;
import com.wf.wflib.probe.api.ProbeNode;
import com.wf.wflib.probe.api.ProbeProviders;
import com.wf.wflib.recon.api.SeismicEvents;

public final class SensorProbe {

    private static final String KEY = "wfcore.sensor.";
    private static final int DIM = 0xFFB8AEA3;

    private SensorProbe() {}

    public static void register() {
        ProbeProviders.addBlockNodes(WFCore.id("sensor_station"), be -> be instanceof GridStationMachine station && station.isFormed(),
                SensorProbe::nodes, ProbeProviders.CAPABILITY_PRIORITY);
    }

    private static void nodes(List<ProbeNode> out, ProbeContext ctx, BlockEntity be) {
        GridStationMachine station = (GridStationMachine) be;
        Direction front = station.getFrontFacing();
        Vec3 at = Vec3.atCenterOf(station.getBlockPos()).relative(front, 0.52);
        out.add(new ProbeNode("station", at, info -> readout(info, station)).colour(StationDisplay.tone(station.getStatus())));
    }

    private static void readout(ProbeInfo info, GridStationMachine station) {
        Status status = station.getStatus();
        int tone = StationDisplay.tone(status);
        info.title(station.getDefinition().asStack().getHoverName());
        String name = status.name().toLowerCase(Locale.ROOT);
        info.text(Component.translatable(StationDisplay.statusKey(station)), tone);
        if (status == Status.STARTING) {
            float left = station.getStartTicks() - station.getProgress(0);
            info.bar(1 - left / station.getStartTicks(), 110, tone, Component.translatable(KEY + "ready_in", (int) Math.ceil(left / 20)));
        } else if (status != Status.ONLINE) {
            info.text(Component.translatable(KEY + "help." + name, station.getDraw()), DIM);
        }
        if (station instanceof SeismicStationMachine) {
            int tnt = (int) SeismicEvents.reachOf(SeismicEvents.TNT_ENERGY, station.getRange());
            info.entry(Component.translatable(KEY + "hears_tnt"), Component.translatable(KEY + "up_to", tnt));
        } else {
            info.entry(Component.translatable(KEY + "range"), Component.translatable(KEY + "blocks", (int) station.getRange()));
        }
        if (station instanceof NetworkStationMachine net) {
            info.entry(Component.translatable(KEY + "draw"), Component.translatable(KEY + "eu_t", net.getDraw()));
            if (status == Status.ONLINE) {
                info.entry(Component.translatable(KEY + "carried"), Component.literal(Integer.toString(net.getCarried())));
            }
        }
        if (station instanceof RelayMastMachine mast) {
            reach(info, (int) mast.getRange(), RelayMastMachine.STEP, "further");
            reach(info, (int) mast.getRange(), -RelayMastMachine.STEP, "nearer");
        }
        if (station.getHops() >= 0) {
            info.entry(Component.translatable(KEY + "unattended"), Component.translatable(KEY + (station.isHolding() ? "unattended.yes" : "unattended.no")));
        }
        if (station.getHops() > 0 || station.getHops() == 0 && !(station instanceof NetworkHubMachine)) {
            info.entry(Component.translatable(KEY + "link"), Component.translatable(KEY + "hops", station.getHops()));
        }
        if (station instanceof SeismicStationMachine seismic && seismic.getHeardAt() > 0) {
            info.entry(Component.translatable(KEY + "heard"), Component.translatable(KEY + "blocks", seismic.getHeardDistance()));
        }
        if (station instanceof ThermalStationMachine thermal && status == Status.ONLINE) {
            info.entry(Component.translatable(KEY + "contacts"), Component.literal(Integer.toString(thermal.getContacts().length)));
        }
        if (station instanceof RadarStationMachine radar && status == Status.ONLINE) {
            info.entry(Component.translatable(KEY + "radar.contacts"), Component.literal(Integer.toString(radar.getContacts().length)));
        }
        if (station instanceof SonarStationMachine sonar && status == Status.ONLINE) {
            info.entry(Component.translatable(KEY + "sonar.contacts"), Component.literal(Integer.toString(sonar.getContacts().length)));
        }
    }

    private static void reach(ProbeInfo info, int now, int step, String key) {
        int next = Math.clamp(now + step, RelayMastMachine.shortest(), RelayMastMachine.longest());
        ProbeAction row = ProbeAction.of(RelayMastMachine.TUNE, next, Component.translatable(KEY + "relay." + key, Math.abs(step)));
        info.action(next == now ? row.unavailable(Component.translatable(KEY + "relay.limit")) :
                row.noted(Component.translatable(KEY + "eu_t", RelayMastMachine.draw(next))));
    }
}
