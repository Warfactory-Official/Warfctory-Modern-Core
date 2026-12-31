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
import com.wf.gemrender.light.Lights;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/** Live assembly lines. CA present only. */
public final class AssemblyLines {

    /** Blocks; beyond it nothing is kept. */
    private static final double RANGE = 128;

    private static final Map<BlockPos, AssemblyLine> LINES = new HashMap<>();
    private static @Nullable ClientLevel level;

    private AssemblyLines() {}

    public static void install() {
        AssemblyRig.init();
        WalkerGantry.init();
        DepotTracks.init();
        NeoForge.EVENT_BUS.addListener(AssemblyLines::tick);
        NeoForge.EVENT_BUS.addListener(AssemblyLines::render);
        Lights.register((sink, partial) -> LINES.values().forEach(line -> line.lights(sink, Util.getMillis())));
    }

    /** Resource reload: vehicle models are replaced. */
    public static void clear() {
        LINES.values().forEach(AssemblyLine::release);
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
            AssemblyLine line = LINES.get(pos);
            if (line == null || !line.fits(machine)) {
                if (line != null) {
                    line.release();
                }
                line = new AssemblyLine(machine, layout(machine));
                LINES.put(pos, line);
            }
            line.tick(level, machine);
        }
    }

    private static @Nullable LightGroundVehicleFactoryMachine machine(BlockPos pos, Vec3 eye) {
        return pos.closerToCenterThan(eye, RANGE) &&
                MetaMachine.getMachine(level, pos) instanceof LightGroundVehicleFactoryMachine machine && machine.isFormed() &&
                layout(machine) != null && machine.getClearanceBox().getXsize() > 1 ? machine : null;
    }

    private static @Nullable AssemblyRig.Layout layout(LightGroundVehicleFactoryMachine machine) {
        return machine.getDefinition() == WFMachines.LIGHT_GROUND_VEHICLE_FACTORY.get() ? AssemblyRig.LIGHT :
                machine.getDefinition() == WFMachines.TANK_ASSEMBLY.get() ? AssemblyRig.TANK :
                machine.getDefinition() == WFMachines.WALKER_GANTRY.get() ? WalkerGantry.INSTANCE :
                machine.getDefinition() == WFMachines.HEAVY_VEHICLE_DEPOT.get() ? DepotTracks.INSTANCE : null;
    }

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        draw(new Matrix4f(), event.getFrustum(), event.getCamera().getPosition(),
                event.getPartialTick().getGameTimeDeltaPartialTick(false));
    }

    /** @param view world axes, camera -> pass space */
    public static void draw(Matrix4f view, Frustum frustum, Vec3 camera, float partial) {
        for (AssemblyLine line : LINES.values()) {
            if (frustum.isVisible(line.bounds)) {
                line.draw(view, camera, partial);
            }
        }
    }
}
