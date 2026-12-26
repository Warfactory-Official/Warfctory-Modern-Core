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

import com.norwood.wfcore.common.machine.NavalVehicleDeployerMachine;
import com.norwood.wfcore.common.machine.VehicleFactoryOverlayTracker;
import com.wf.gemrender.light.Lights;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/** Ships under construction before naval deployers. CA present only. */
public final class ShipyardLines {

    /** Blocks; beyond it nothing is kept. A carrier's far end lies 400 out. */
    private static final double RANGE = 384;

    private static final Map<BlockPos, ShipyardLine> LINES = new HashMap<>();
    private static @Nullable ClientLevel level;

    private ShipyardLines() {}

    static void install() {
        NeoForge.EVENT_BUS.addListener(ShipyardLines::tick);
        NeoForge.EVENT_BUS.addListener(ShipyardLines::render);
        Lights.register((sink, partial) -> LINES.values().forEach(line -> line.lights(sink, Util.getMillis())));
    }

    /** Resource reload: ship models are replaced. */
    static void clear() {
        LINES.values().forEach(ShipyardLine::release);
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
            NavalVehicleDeployerMachine machine = machine(pos, eye);
            if (machine != null) {
                LINES.computeIfAbsent(pos, k -> new ShipyardLine()).tick(level, machine, eye);
            }
        }
    }

    private static @Nullable NavalVehicleDeployerMachine machine(BlockPos pos, Vec3 eye) {
        return pos.closerToCenterThan(eye, RANGE) &&
                MetaMachine.getMachine(level, pos) instanceof NavalVehicleDeployerMachine machine && machine.isFormed() ? machine : null;
    }

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            draw(new Matrix4f(), event.getFrustum(), event.getCamera().getPosition(),
                    event.getPartialTick().getGameTimeDeltaPartialTick(false));
        }
    }

    /** @param view world axes, camera -> pass space */
    public static void draw(Matrix4f view, Frustum frustum, Vec3 camera, float partial) {
        LINES.values().forEach(line -> line.draw(view, frustum, camera, partial));
    }
}
