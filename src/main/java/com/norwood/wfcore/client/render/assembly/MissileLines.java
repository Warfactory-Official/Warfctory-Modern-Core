package com.norwood.wfcore.client.render.assembly;

import com.gregtechceu.gtceu.api.machine.MetaMachine;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

import com.norwood.wfcore.common.machine.MissileFactoryMachine;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/** Live missile factories. CA present only. */
public final class MissileLines {

    /** Blocks; beyond it nothing is kept. */
    private static final double RANGE = 128;

    private static final Map<BlockPos, MissileLine> LINES = new HashMap<>();
    private static @Nullable ClientLevel level;

    private MissileLines() {}

    public static void install() {
        MissileCrane.init();
        SiloCrane.init();
        NeoForge.EVENT_BUS.addListener(MissileLines::tick);
        NeoForge.EVENT_BUS.addListener(MissileLines::render);
    }

    /** Resource reload: airframes are replaced. */
    public static void clear() {
        LINES.values().forEach(MissileLine::release);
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
            MissileFactoryMachine machine = machine(entry.getKey(), eye);
            boolean gone = machine == null || !entry.getValue().fits(machine);
            if (gone) {
                entry.getValue().release();
            }
            return gone;
        });
        for (BlockPos pos : MissileFactoryMachine.loadedOnClient()) {
            MissileFactoryMachine machine = machine(pos, eye);
            if (machine != null) {
                LINES.computeIfAbsent(pos, at -> new MissileLine(machine)).tick(level, machine);
            }
        }
    }

    private static @Nullable MissileFactoryMachine machine(BlockPos pos, Vec3 eye) {
        return pos.closerToCenterThan(eye, RANGE) &&
                MetaMachine.getMachine(level, pos) instanceof MissileFactoryMachine machine && machine.isFormed() ? machine : null;
    }

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            draw(new Matrix4f(), event.getFrustum(), event.getCamera().getPosition(),
                    event.getPartialTick().getGameTimeDeltaPartialTick(false));
        }
    }

    /** @param view world axes, camera -> pass space */
    public static void draw(Matrix4f view, Frustum frustum, Vec3 camera, float partial) {
        for (MissileLine line : LINES.values()) {
            if (frustum.isVisible(line.bounds)) {
                line.draw(view, camera, partial);
            }
        }
    }
}
