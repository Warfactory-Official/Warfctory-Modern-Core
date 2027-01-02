package com.norwood.wfcore.client.render.assembly;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.common.machine.MissileLauncherMachine;
import com.norwood.wfcore.common.machine.SiloLift;
import com.wf.wflib.missile.api.MissileItem;
import com.wf.wflib.missile.api.MissileModels;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.WeakHashMap;

/** The crane on one silo's rim, geometry of tools/silo_crane_model.py. Render thread. CA present only. */
public final class SiloCrane {

    private static final MachineModel MODEL = AssemblyRig.model("silo_crane");
    /** Of the model: height of a leg's tube, feet over the rim, tubes of a leg. */
    private static final float TUBE = 3.1F, FEET = 0.3F;
    private static final int TUBES = 4;
    /** Of the model: trolley's underside over the girders', hook block over the hinge. */
    private static final float TROLLEY = -0.1F, BLOCK = 0.75F;
    /** Ticks unseen after which the clock starts anew. */
    private static final int UNSEEN = 40;

    private static final Map<MissileLauncherMachine, SiloCrane> CRANES = new WeakHashMap<>();

    private HandOffClock clock = clock();
    /** Game time of the last tick, {@link HandOffClock#NEVER} at first. */
    private long ticked = HandOffClock.NEVER;
    private SiloLift.@Nullable Job job;

    private SiloCrane() {}

    private static HandOffClock clock() {
        return new HandOffClock(MissileLauncherMachine.LOADING_STEP, SiloLift.END);
    }

    /** Class load declares the model. */
    static void init() {}

    public static SiloCrane of(MissileLauncherMachine machine) {
        SiloCrane crane = CRANES.computeIfAbsent(machine, m -> new SiloCrane());
        crane.tick(machine);
        return crane;
    }

    private void tick(MissileLauncherMachine machine) {
        Level level = machine.getLevel();
        long now = level == null ? 0 : level.getGameTime();
        int due = HandOffClock.due(ticked, now, UNSEEN);
        if (due == 0) {
            return;
        }
        if (due < 0) {
            clock = clock();
            due = 1;
        }
        ticked = now;
        if (machine.loadingTick() >= 0 && machine.getLoadingStack().getItem() instanceof MissileItem missile) {
            ResourceLocation airframe = missile.modelId();
            job = new SiloLift.Job(machine.loadingFrom().toVector3f(), machine.loadingHeading(), (float) MissileModels.length(airframe),
                    depth(airframe), machine.craneHome());
        }
        for (int i = 0; i < due; i++) {
            clock.tick(machine.loadingMessage(), machine.loadingTick(), machine.loadingBack());
        }
    }

    /** Middle line to the skin under the magnets. */
    private static float depth(ResourceLocation airframe) {
        double depth = 0;
        for (int i = -1; i <= 1; i++) {
            depth = Math.max(depth, MissileModels.underside(airframe, i * SiloLift.MAGNETS, 0.3));
        }
        return (float) depth;
    }

    private boolean runs() {
        return job != null && clock.running();
    }

    /** Missile on the crane -> silo; null = it stands on the pad. Only once the silo has it. */
    public @Nullable Matrix4f hanging(float partial) {
        return runs() && clock.at(partial) < SiloLift.SET ? SiloLift.at(clock.at(partial), job).missile(job.depth()) : null;
    }

    /** @param silo the axes of {@link SiloLift} -> pass space */
    public void draw(MissileLauncherMachine machine, Matrix4f silo, float partial, int light) {
        SiloLift.Crane at = runs() ? SiloLift.at(clock.at(partial), job) : SiloLift.parked(machine.craneHome());
        float legs = at.girder() - SiloLift.RIM, hook = at.hinge() + BLOCK, top = at.girder() + TROLLEY;
        AssemblyRig.draw(MODEL, silo, light, (name, m) -> {
            m.set(at.boom());
            switch (name) {
                case "ring" -> m.translate(0, SiloLift.RIM, 0);
                case "boom" -> m.translate(0, at.girder(), 0);
                case "trolley" -> m.translate(0, at.girder(), at.trolley());
                case "cable" -> m.translate(0, hook, at.trolley()).scale(1, Math.max(0.01F, top - hook), 1);
                case "hook" -> m.translate(0, at.hinge(), at.trolley()).rotateY(at.heading() - at.slew());
                case "grapple" -> m.set(at.grapple());
                default -> {
                    int tube = name.charAt(name.length() - 1) - '0';
                    m.translate(0, SiloLift.RIM + FEET + (legs - FEET - TUBE) * tube / (TUBES - 1), 0);
                }
            }
        });
    }
}
