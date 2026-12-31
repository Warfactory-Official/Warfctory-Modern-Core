package com.norwood.wfcore.client.render.assembly;

import com.gregtechceu.gtceu.api.machine.MetaMachine;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.common.machine.LightGroundVehicleFactoryMachine;
import com.norwood.wfcore.common.machine.VehicleFactoryOverlayTracker;
import com.norwood.wfcore.integration.combinedassault.drone.AssemblySiteMachine;
import com.wf.gemrender.light.Lights;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/** Live aircraft assemblers. CA present only. */
public final class AircraftLines {

    /** Blocks; beyond it nothing is kept. */
    private static final double RANGE = 128;

    private static final Map<BlockPos, AircraftLine> LINES = new HashMap<>();
    private static @Nullable ClientLevel level;

    private AircraftLines() {}

    public static void install() {
        AircraftHall.init();
        SiteLine.init();
        NeoForge.EVENT_BUS.addListener(AircraftLines::tick);
        NeoForge.EVENT_BUS.addListener(AircraftLines::render);
        Lights.register((sink, partial) -> LINES.values().forEach(line -> line.lights(sink, Util.getMillis())));
    }

    /** Resource reload: vehicle models are replaced. */
    public static void clear() {
        LINES.values().forEach(AircraftLine::release);
        LINES.clear();
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) {
            clear();
            level = mc.level;
        }
        if (level == null || mc.isPaused()) {
            return;
        }
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        LINES.entrySet().removeIf(entry -> {
            boolean gone = machine(entry.getKey(), eye) == null;
            if (gone) {
                entry.getValue().release();
            }
            return gone;
        });
        for (BlockPos pos : VehicleFactoryOverlayTracker.positions()) {
            LightGroundVehicleFactoryMachine machine = machine(pos, eye);
            if (machine == null) {
                continue;
            }
            AircraftLine line = LINES.get(pos);
            if (line == null || !line.fits(machine)) {
                if (line != null) {
                    line.release();
                }
                line = machine instanceof AssemblySiteMachine site ? new SiteLine(site) : new HallLine(machine, hall(machine));
                LINES.put(pos, line);
            }
            line.tick(level, machine);
        }
    }

    private static @Nullable LightGroundVehicleFactoryMachine machine(BlockPos pos, Vec3 eye) {
        return pos.closerToCenterThan(eye, RANGE) &&
                MetaMachine.getMachine(level, pos) instanceof LightGroundVehicleFactoryMachine machine && machine.isFormed() &&
                (machine instanceof AssemblySiteMachine site ? site.wanted() != null : hall(machine) != null && machine.getClearanceBox().getXsize() > 1)
                ? machine : null;
    }

    private static @Nullable AircraftHall hall(LightGroundVehicleFactoryMachine machine) {
        return machine.getDefinition() == WFMachines.HEAVY_PLANE_ASSEMBLER.get() ? AircraftHall.HEAVY :
                machine.getDefinition() == WFMachines.HELICOPTER_ASSEMBLER.get() ? AircraftHall.HELICOPTER :
                machine.getDefinition() == WFMachines.LIGHT_PLANE_ASSEMBLER.get() ? AircraftHall.LIGHT : null;
    }

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            draw(new Matrix4f(), event.getFrustum(), event.getCamera().getPosition(),
                    event.getPartialTick().getGameTimeDeltaPartialTick(false));
        }
    }

    /** @param view world axes, camera -> pass space */
    public static void draw(Matrix4f view, Frustum frustum, Vec3 camera, float partial) {
        for (AircraftLine line : LINES.values()) {
            if (frustum.isVisible(line.bounds)) {
                line.draw(view, camera, partial);
            }
        }
    }
}
