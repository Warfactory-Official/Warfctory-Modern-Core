package com.norwood.wfcore.client.render.assembly;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;

import net.minecraft.Util;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.common.machine.LightGroundVehicleFactoryMachine;
import com.norwood.wfcore.common.machine.NavalVehicleDeployerMachine;
import com.norwood.wfcore.integration.combinedassault.Shipyard;
import com.wf.combinedassault.render.fx.WorkshopFx;
import com.wf.combinedassault.render.gem.VehicleAssembly.Work;
import com.wf.combinedassault.render.gem.ShipAssembly;
import com.wf.combinedassault.render.gem.ship.ShipMotion;
import com.wf.gemrender.light.LightSink;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** The ship one naval deployer is building, in its floating dock. Client thread. CA present only. */
final class ShipyardLine {

    /** Ticks the finished build waits for its ship to arrive, then for that to be drawn; both drawn. */
    private static final int HANDOVER = 200;
    private static final int LOADING = 60;
    private static final int OVERLAP = 2;
    /** Build shown late: share of it caught up a tick. */
    private static final float CATCH_UP = 0.01F;
    /** Ticks after coming into view in which a build under way is taken up where it is. */
    private static final int JOINING = 40;
    /** Ticks a block the dock takes under. */
    private static final float SINKING = 3;
    private static final float WHEEL = 2 * AssemblyRig.TOOLS / 8;
    private static final int SPARKS = 4;
    private static final double SPARK_RANGE = 96;

    /** Block sheets, one tile a block. */
    private static final ShipAssembly.Look LOOK = new ShipAssembly.Look(
            sheet("casings/steam/steel/side"), sheet("casings/solid/machine_casing_solid_steel"), sheet("casings/steam/steel/side"));

    private @Nullable ShipAssembly build;
    private @Nullable Shipyard.Berth berth;
    private int duration = 1;
    private int age;
    private int synced;
    /** {@link #synced} run on at the machine's rate. */
    private int reached;
    private float shown;
    private float shownBefore;
    private int handover;
    private int afloat;
    /** 0..1, dock going under; {@code launched}: without the ship. */
    private float sunk;
    private float sunkBefore;
    private boolean launched;
    private float[] wheel = {};
    private float[] wheelBefore = {};
    private int light;
    private final List<Vec3> welds = new ArrayList<>();
    private final WorkshopSounds sounds = new WorkshopSounds();
    private final List<Vector3f> seams = new ArrayList<>();

    private static ResourceLocation sheet(String name) {
        return ResourceLocation.fromNamespaceAndPath("gtceu", "textures/block/" + name + ".png");
    }

    void release() {
        if (build != null) {
            build.release();
            build = null;
        }
        sounds.quiet();
        berth = null;
        handover = afloat = 0;
        reached = 0;
        shown = shownBefore = sunk = sunkBefore = 0;
        launched = false;
    }

    void tick(ClientLevel level, NavalVehicleDeployerMachine machine, Vec3 eye) {
        welds.clear();
        sounds.tick();
        shownBefore = shown;
        age++;
        sunkBefore = sunk;
        wheelBefore = wheel.clone();
        if (sunk > 0) {
            sink();
            return;
        }
        boolean taken = berth != null && Shipyard.taken(berth, level);
        if (handover > 0) {
            afloat = ShipAssembly.afloat(level, berth.origin(), berth.hull()) ? afloat + 1 : 0;
            handover = Math.min(handover - 1, taken ? LOADING : HANDOVER);
            if (afloat > OVERLAP || handover == 0) {
                launched = true;
                sink();
            }
            return;
        }
        boolean running = machine.getRecipeLogic().isWorking();
        ResourceLocation making = machine.making();
        int now = machine.getBuildProgress();
        int progress = now != synced || !running ? now :
                Math.min(reached + 1, now + LightGroundVehicleFactoryMachine.PROGRESS_STEP);
        synced = now;
        if (build != null && reached >= duration - LightGroundVehicleFactoryMachine.PROGRESS_STEP &&
                (making == null || taken || progress < duration / 2)) {
            shown = duration;
            handover = HANDOVER;
            return;
        }
        Shipyard.Berth wanted = machine.berth(making);
        if (build != null && !berth.equals(wanted)) {
            sink();
            return;
        }
        if (wanted == null) {
            return;
        }
        if (build == null) {
            if (Shipyard.taken(wanted, level)) {
                return;
            }
            GTRecipe recipe = machine.getRecipeLogic().getLastUnrolledRecipe();
            duration = recipe.duration;
            berth = wanted;
            build = ShipAssembly.open(making, level, berth.origin(), berth.yaw(), duration, AssemblyRig.REACH, LOOK);
            shown = shownBefore = age > JOINING && progress > duration * CATCH_UP * 4 ? 0 : progress;
        }
        reached = progress;
        light = LevelRenderer.getLightColor(level, BlockPos.containing(berth.origin().x, berth.hull().maxY + 2, berth.origin().z));
        if (build == null || !build.ready(Util.backgroundExecutor())) {
            return;
        }
        // Synced progress comes in uneven steps: own clock at the machine's rate, pulled to it.
        float late = progress - shown;
        shown = Mth.clamp(late > 4 ? shown + Math.min(late, Math.max(1.5F, duration * CATCH_UP))
                : shown + (running ? 1 + 0.1F * (late - 1) : 0.3F * late), 0, duration);
        tools(level, eye, running);
    }

    private void sink() {
        ShipMotion motion = build == null ? null : build.motion();
        if (motion == null || sunk >= 1) {
            release();
            return;
        }
        sunk = Math.min(1, sunk + 1 / (motion.depth() * SINKING));
    }

    private void tools(ClientLevel level, Vec3 eye, boolean running) {
        ShipMotion motion = build.motion();
        float at = shown / duration, ahead = Math.min(1, at + 8F / duration);
        if (wheel.length != motion.cranes() * 2) {
            wheel = new float[motion.cranes() * 2];
            wheelBefore = wheel.clone();
        }
        Matrix4f axes = build.axes(at, 0);
        Vector3f tool = new Vector3f(), normal = new Vector3f();
        for (int arm = 0; arm < wheel.length; arm++) {
            float turn = AssemblyRig.turn(tool(motion.arm(arm / 2, arm % 2 * 2 - 1, ahead, tool, normal)), wheel[arm]);
            wheel[arm] += Mth.clamp(turn - wheel[arm], -WHEEL, WHEEL);
            if (!running) {
                continue;
            }
            ShipMotion.Work work = motion.arm(arm / 2, arm % 2 * 2 - 1, at, tool, normal);
            sounds.tool(arm, tool(work), berth.origin().add(new Vec3(axes.transformPosition(new Vector3f(tool)))), false);
            if (work == ShipMotion.Work.WELD) {
                spark(level, eye, axes, tool, normal);
            }
        }
        if (!running) {
            return;
        }
        motion.welds(at, seams);
        for (int k = 0; k < SPARKS && !seams.isEmpty(); k++) {
            spark(level, eye, axes, seams.get(level.random.nextInt(seams.size())), normal.set(0, 1, 0));
        }
    }

    private static Work tool(ShipMotion.Work work) {
        return switch (work) {
            case MOVE -> Work.MOVE;
            case WELD -> Work.WELD;
            case SPRAY -> Work.SPRAY;
        };
    }

    private void spark(ClientLevel level, Vec3 eye, Matrix4f axes, Vector3f at, Vector3f normal) {
        Vec3 out = new Vec3(axes.transformDirection(new Vector3f(normal)));
        Vec3 point = berth.origin().add(new Vec3(axes.transformPosition(new Vector3f(at)))).add(out.scale(0.03));
        if (point.closerThan(eye, SPARK_RANGE)) {
            WorkshopFx.weld(level, point, out);
            welds.add(point.add(out.scale(0.15)));
        }
    }

    void lights(LightSink sink, long time) {
        for (Vec3 weld : welds) {
            float flicker = 0.55F + 0.45F * Mth.sin(time * 0.071F + (float) weld.x * 9) * Mth.sin(time * 0.043F);
            sink.point(weld.x, weld.y, weld.z, 5, 0xA8C8FF, 0.7F * flicker, false);
        }
    }

    /** @param view world axes, camera -> pass space */
    void draw(Matrix4f view, Frustum frustum, Vec3 camera, float partial) {
        ShipMotion motion = build == null ? null : build.motion();
        if (motion == null) {
            return;
        }
        AABB bounds = build.bounds().move(berth.origin());
        if (!frustum.isVisible(bounds)) {
            return;
        }
        Matrix4f pose = new Matrix4f(view).translate(berth.origin().subtract(camera).toVector3f());
        float at = Mth.lerp(partial, shownBefore, shown) / duration, down = Mth.lerp(partial, sunkBefore, sunk);
        build.draw(at, down, !launched, pose, light);

        Matrix4f arms = pose.mul(build.axes(at, down)).scale(motion.armScale);
        Vector3f tool = new Vector3f(), normal = new Vector3f(), foot = new Vector3f();
        for (int arm = 0; arm < wheel.length; arm++) {
            int side = arm % 2 * 2 - 1;
            motion.arm(arm / 2, side, at, tool, normal);
            motion.shoulder(side, tool.z, foot);
            AssemblyRig.arm(AssemblyRig.STEEL.arm(), arms, foot.div(motion.armScale), tool.div(motion.armScale), normal,
                    Mth.lerp(partial, wheelBefore[arm], wheel[arm]), light);
        }
    }
}
