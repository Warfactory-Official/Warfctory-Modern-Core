package com.norwood.wfcore.client.render.assembly;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.common.sound.WFSounds;
import com.wf.combinedassault.render.gem.VehicleAssembly.Work;
import com.wf.wflib.audio.api.AudioCategory;
import com.wf.wflib.audio.api.SoundSpec;
import com.wf.wflib.audio.api.client.Emitter;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** Tools of one assembler, each driven once a tick while it is there; client thread. */
public final class WorkshopSounds {

    private static final SoundSpec WELD = new SoundSpec(WFSounds.ASSEMBLY_WELD.getId(), 0.8F, 1, 0.08F, 48, 0);
    private static final SoundSpec SPRAY = new SoundSpec(WFSounds.ASSEMBLY_SPRAY.getId(), 0.7F, 1, 0.08F, 40, 0);
    private static final SoundSpec BOLT = new SoundSpec(WFSounds.ASSEMBLY_BOLT.getId(), 0.9F, 1, 0.08F, 48, 0);
    private static final SoundSpec GRAB = new SoundSpec(ResourceLocation.fromNamespaceAndPath("combinedassault", "walker_servo"), 0.6F, 1.1F, 0.2F, 40, 0);
    private static final SoundSpec SEATED = new SoundSpec(WFSounds.DEPOT_CRATE.getId(), 0.8F, 0.95F, 0.2F, 48, 0);
    private static final SoundSpec HOIST = new SoundSpec(WFSounds.DRONE_CARGO_LIFT.getId(), 0.85F, 0.9F, 0.1F, 64, 0);
    private static final SoundSpec LANDED = new SoundSpec(WFSounds.DEPOT_CRATE.getId(), 1, 0.6F, 0.1F, 64, 0);
    private static final SoundSpec ARM = new SoundSpec(WFSounds.ASSEMBLY_SERVO.getId(), 0.7F, 1.1F, 0.15F, 40, 0);
    private static final SoundSpec HALT = new SoundSpec(WFSounds.ASSEMBLY_SERVO_STOP.getId(), 0.6F, 1, 0.12F, 40, 0);
    private static final SoundSpec WINCH = new SoundSpec(WFSounds.SENSOR_WINCH.getId(), 0.8F, 0.85F, 0.1F, 56, 0);
    /** Blocks a tick: loudest, and too slow to hear. */
    private static final float FAST = 0.09F, STILL = 0.004F;
    private static final float SPOOL = 0.25F;
    private static final float SLOW_PITCH = 0.75F;
    /** Of {@link #FAST}: a move has got up to it; a halt after it. */
    private static final float MOVING = 0.7F, HALTED = 0.2F;
    /** Between two bolts at one spot, ticks. */
    private static final int BOLTS = 48;
    private static final int FADE = 5;

    private static final class Tool {
        Work work = Work.MOVE;
        Vec3 at = Vec3.ZERO;
        /** Weld, spray. */
        @Nullable Emitter running;
        @Nullable Emitter motor;
        /** 0..1 */
        float speed;
        boolean moving;
        int bolt;
        boolean touched;
    }

    private final Map<Integer, Tool> tools = new HashMap<>();

    /** Before the tools of a tick: those not driven in the last one fall silent. */
    public void tick() {
        tools.values().removeIf(tool -> {
            boolean gone = !tool.touched;
            tool.touched = false;
            if (gone) {
                quiet(tool);
            }
            return gone;
        });
    }

    public void quiet() {
        tools.values().forEach(WorkshopSounds::quiet);
        tools.clear();
    }

    /** @param heavy hoist: whole sections */
    public void tool(int key, Work work, Vec3 at, boolean heavy) {
        Tool tool = tools.computeIfAbsent(key, k -> new Tool());
        tool.touched = true;
        run(tool, tool.at == Vec3.ZERO ? 0 : (float) at.distanceTo(tool.at), heavy ? WINCH : ARM, at);
        tool.at = at;
        if (!heavy) {
            halt(tool, at);
        }
        if (work != tool.work) {
            tool.running = end(tool.running);
            tool.bolt = 0;
        }
        if ((work == Work.WELD || work == Work.SPRAY) && (tool.running == null || tool.running.isStopped())) {
            SoundSpec spec = work == Work.WELD ? WELD : SPRAY;
            tool.running = near(spec, at) ? play(Emitter.tracking(spec, AudioCategory.VEHICLES, () -> tool.at, true)) : null;
        }
        if (work == Work.BOLT && --tool.bolt <= 0) {
            tool.bolt = BOLTS;
            once(BOLT, at);
        }
        if (work != tool.work) {
            if (work == Work.CARRY) {
                once(heavy ? HOIST : GRAB, at);
            } else if (tool.work == Work.CARRY) {
                once(heavy ? LANDED : SEATED, at);
            }
            tool.work = work;
        }
    }

    private static void halt(Tool tool, Vec3 at) {
        if (tool.speed > MOVING) {
            tool.moving = true;
        } else if (tool.moving && tool.speed < HALTED) {
            tool.moving = false;
            once(HALT, at);
        }
    }

    private static void run(Tool tool, float way, SoundSpec spec, Vec3 at) {
        tool.speed += (Math.min(1, way / FAST) - tool.speed) * SPOOL;
        if (tool.speed < STILL / FAST) {
            tool.motor = end(tool.motor);
            return;
        }
        if (tool.motor == null || tool.motor.isStopped()) {
            tool.motor = near(spec, at) ? Emitter.tracking(spec, AudioCategory.VEHICLES, () -> tool.at, true) : null;
            if (tool.motor != null) {
                tool.motor.setLevel(0);
                play(tool.motor);
            }
        }
        if (tool.motor != null) {
            tool.motor.setLevel((float) Math.sqrt(tool.speed));
            tool.motor.setPitchScale(SLOW_PITCH + (1 - SLOW_PITCH) * tool.speed);
        }
    }

    private static void quiet(Tool tool) {
        tool.running = end(tool.running);
        tool.motor = end(tool.motor);
    }

    private static @Nullable Emitter end(@Nullable Emitter loop) {
        if (loop != null) {
            loop.fadeOut(FADE);
        }
        return null;
    }

    private static void once(SoundSpec spec, Vec3 at) {
        if (near(spec, at)) {
            play(Emitter.at(spec, AudioCategory.VEHICLES, at.x, at.y, at.z, RandomSource.create().nextLong()));
        }
    }

    static boolean near(SoundSpec spec, Vec3 at) {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().closerThan(at, spec.range());
    }

    static Emitter play(Emitter sound) {
        Minecraft.getInstance().getSoundManager().play(sound);
        return sound;
    }
}
