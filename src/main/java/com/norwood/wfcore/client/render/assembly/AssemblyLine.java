package com.norwood.wfcore.client.render.assembly;

import com.gregtechceu.gtceu.api.machine.trait.recipe.RecipeLogic;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;

import net.minecraft.Util;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.common.item.PackagedVehicleItem;
import com.norwood.wfcore.common.machine.LightGroundVehicleFactoryMachine;
import com.wf.combinedassault.render.fx.WorkshopFx;
import com.wf.combinedassault.render.gem.VehicleAssembly;
import com.wf.combinedassault.vehicle.entity.AbstractVehicle;
import com.wf.gemrender.light.LightSink;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** One factory's machinery and the vehicle it is building. Client thread. CA present only. */
final class AssemblyLine {

    /** Finished build stays until its vehicle arrives (tryDeploy: every 10 ticks), at most this long. */
    private static final int HANDOVER = 40;
    /** Ticks a tool swap starts ahead of its work; radians a tick. */
    private static final int SWAP = 8;
    private static final float WHEEL = 2 * AssemblyRig.TOOLS / SWAP;
    /** Build shown late (bed freed): share of it caught up a tick. */
    private static final float CATCH_UP = 0.01F;
    /** Ticks after coming into view in which a build under way is taken up where it is. */
    private static final int JOINING = 40;
    /** Ticks the tools take home from a build that ended or was called off. */
    private static final int HOMING = 20;

    private static final Vector3f UP = new Vector3f(0, 1, 0);

    final AABB bounds;
    private final AssemblyRig.Layout layout;
    private final AABB bed;
    /** Of the vehicle being built; everything below is relative to it. */
    private Vec3 origin;
    private final Vec3 middle;
    private final float yaw;
    private final Matrix4f tunnel = new Matrix4f();
    private final Vector3f[] feeders = new Vector3f[VehicleAssembly.ARMS];
    private final Vector3f[] pickups = new Vector3f[VehicleAssembly.LANES];
    private final Vector3f[] rests = new Vector3f[VehicleAssembly.LANES];
    private VehicleAssembly.Rig rig;

    private @Nullable VehicleAssembly build;
    private @Nullable ResourceLocation vehicle;
    private int duration = 1;
    private int age;
    private int synced;
    /** {@link #synced} run on at the machine's rate. */
    private int reached;
    private float shown;
    private float shownBefore;
    private int handover;
    private boolean running;
    /** Tools as the last build left them. */
    private final List<VehicleAssembly.Job> left = new ArrayList<>();
    private int homing;
    private final float[] wheel = new float[VehicleAssembly.ARMS];
    private final float[] wheelBefore = new float[VehicleAssembly.ARMS];
    private final int[] armLight = new int[VehicleAssembly.ARMS];
    private int light;
    private final List<VehicleAssembly.Job> jobs = new ArrayList<>();
    private final List<VehicleAssembly.Job> ahead = new ArrayList<>();
    private final List<Vec3> welds = new ArrayList<>();
    private final WorkshopSounds sounds = new WorkshopSounds();

    AssemblyLine(LightGroundVehicleFactoryMachine machine, AssemblyRig.Layout layout) {
        this.layout = layout;
        bed = machine.getClearanceBox();
        middle = Vec3.atBottomCenterOf(machine.getSpawnPos());
        yaw = machine.getSpawnYaw();
        bounds = bed.inflate(3).expandTowards(0, layout.runway(), 0);
        around(middle);
    }

    private void around(Vec3 at) {
        if (at.equals(origin)) {
            return;
        }
        if (origin != null) {
            Vector3f back = origin.subtract(at).toVector3f();
            left.forEach(job -> job.at().add(back));
            jobs.clear();
        }
        origin = at;
        Vector3f aside = middle.subtract(at).toVector3f();
        tunnel.translation(aside).rotateY(-yaw * Mth.DEG_TO_RAD);
        Vector3f[] shoulders = new Vector3f[VehicleAssembly.ARMS], travel = new Vector3f[VehicleAssembly.ARMS];
        for (int k = 0; k < VehicleAssembly.ARMS; k++) {
            float x = (k & 1) == 0 ? 1 : -1, z = (k & 2) == 0 ? 1 : -1;
            Vector3f base = tunnel.transformPosition(layout.base(x, z));
            int lane = VehicleAssembly.arm(yaw, new Vector3f(base).sub(aside));
            shoulders[lane] = base.add(0, AssemblyRig.SHOULDER, 0);
            travel[lane] = tunnel.transformDirection(layout.travel(x, z));
            feeders[lane] = tunnel.transformPosition(layout.feeder(x, z));
            pickups[lane] = new Vector3f(feeders[lane]).add(0, 0.55F, 0);
            rests[lane] = tunnel.transformPosition(layout.rest(x, z));
        }
        float end = layout.runwayHalf() - 0.9F;
        pickups[VehicleAssembly.CRANE] = tunnel.transformPosition(new Vector3f(0, layout.runway() - AssemblyRig.HOOK_TOP, -end));
        rests[VehicleAssembly.CRANE] = tunnel.transformPosition(new Vector3f(0, layout.runway() - 1.7F, -end));
        rig = new VehicleAssembly.Rig(pickups, rests, shoulders, travel, AssemblyRig.REACH, AssemblyRig.TOOL,
                AssemblyRig.ENGINE_SIZE);
    }

    /** Built for the structure as it is now. */
    boolean fits(LightGroundVehicleFactoryMachine machine) {
        return bed.equals(machine.getClearanceBox()) && yaw == machine.getSpawnYaw();
    }

    /** Tools leave the build for home. */
    private void home() {
        if (build != null && build.ready(Util.backgroundExecutor())) {
            build.jobs(shown / duration, left);
            homing = HOMING;
        }
    }

    void release() {
        if (build != null) {
            build.release();
            build = null;
        }
        sounds.quiet();
        vehicle = null;
        handover = 0;
        reached = 0;
        shown = shownBefore = 0;
    }

    void tick(ClientLevel level, LightGroundVehicleFactoryMachine machine) {
        RecipeLogic logic = machine.getRecipeLogic();
        light = light(level, tunnel.transformPosition(new Vector3f(0, 1.2F, 0)), tunnel.transformPosition(new Vector3f(0, 2.8F, 0)));
        for (int lane = 0; lane < armLight.length; lane++) {
            Vector3f base = jobs.isEmpty() ? base(lane, rests[lane], UP) : base(lane, jobs.get(lane).at(), jobs.get(lane).normal());
            armLight[lane] = light(level, base, new Vector3f(base).add(0, 1.5F, 0));
        }
        welds.clear();
        sounds.tick();
        shownBefore = shown;
        age++;
        System.arraycopy(wheel, 0, wheelBefore, 0, wheel.length);
        running = logic.isWorking();
        homing = Math.max(0, homing - 1);

        boolean occupied = !level.getEntitiesOfClass(AbstractVehicle.class, bed).isEmpty();
        if (handover > 0) {
            if (--handover == 0 || occupied) {
                release();
            }
            return;
        }
        GTRecipe recipe = logic.isIdle() ? null : logic.getLastUnrolledRecipe();
        ResourceLocation making = product(recipe);
        int now = machine.getBuildProgress();
        int progress = now != synced || !running ? now :
                Math.min(reached + 1, now + LightGroundVehicleFactoryMachine.PROGRESS_STEP);
        synced = now;
        if (build != null && reached >= duration - LightGroundVehicleFactoryMachine.PROGRESS_STEP &&
                (making == null || occupied || progress < duration / 2)) {
            home();
            shown = duration;
            handover = HANDOVER;
            return;
        }
        if (making == null || occupied) {
            home();
            release();
            return;
        }
        duration = recipe.duration;
        if (!making.equals(vehicle)) {
            home();
            release();
            vehicle = making;
            around(Vec3.atBottomCenterOf(machine.getSpawnPos(making)));
            build = VehicleAssembly.open(making, level, origin, yaw, duration, rig, layout.scheme());
            shown = shownBefore = age > JOINING && progress > duration * CATCH_UP * 4 ? 0 : progress;
        }
        reached = progress;
        if (build == null || !build.ready(Util.backgroundExecutor())) {
            return;
        }
        // Synced progress comes in uneven steps: own clock at the machine's rate, pulled to it.
        float late = progress - shown;
        shown = Mth.clamp(late > 4 ? shown + Math.min(late, Math.max(1.5F, duration * CATCH_UP))
                : shown + (running ? 1 + 0.1F * (late - 1) : 0.3F * late), 0, duration);

        float at = shown / duration;
        build.jobs(at, jobs);
        build.jobs(Math.min(1, at + (float) SWAP / duration), ahead);
        for (int lane = 0; lane < VehicleAssembly.ARMS; lane++) {
            VehicleAssembly.Job job = jobs.get(lane);
            float tool = AssemblyRig.turn(ahead.get(lane).work(), wheel[lane]);
            wheel[lane] += Mth.clamp(tool - wheel[lane], -WHEEL, WHEEL);
            if (!running) {
                continue;
            }
            Vec3 point = origin.add(job.at().x, job.at().y, job.at().z);
            Vec3 normal = new Vec3(job.normal());
            sounds.tool(lane, job.work(), point, false);
            if (job.work() == VehicleAssembly.Work.WELD) {
                WorkshopFx.weld(level, point.add(normal.scale(0.03)), normal);
                welds.add(point.add(normal.scale(0.15)));
            }
        }
        if (running) {
            VehicleAssembly.Job crane = jobs.get(VehicleAssembly.CRANE);
            sounds.tool(VehicleAssembly.CRANE, crane.work(), origin.add(crane.at().x, crane.at().y, crane.at().z), true);
        }
    }

    private static @Nullable ResourceLocation product(@Nullable GTRecipe recipe) {
        if (recipe != null) {
            for (ItemStack out : RecipeHelper.getOutputItems(recipe)) {
                ResourceLocation id = PackagedVehicleItem.getVehicleId(out);
                if (id != null) {
                    return id;
                }
            }
        }
        return null;
    }

    private int light(ClientLevel level, Vector3f a, Vector3f b) {
        int one = LevelRenderer.getLightColor(level, BlockPos.containing(origin.add(a.x, a.y, a.z)));
        int two = LevelRenderer.getLightColor(level, BlockPos.containing(origin.add(b.x, b.y, b.z)));
        return LightTexture.pack(Math.max(LightTexture.block(one), LightTexture.block(two)),
                Math.max(LightTexture.sky(one), LightTexture.sky(two)));
    }

    void lights(LightSink sink, long time) {
        for (Vec3 weld : welds) {
            float flicker = 0.55F + 0.45F * Mth.sin(time * 0.071F + (float) weld.x * 9) * Mth.sin(time * 0.043F);
            sink.point(weld.x, weld.y, weld.z, 5, 0xA8C8FF, 0.7F * flicker, false);
        }
    }

    private Vector3f base(int lane, Vector3f tool, Vector3f normal) {
        return rig.shoulder(lane, new Vector3f(tool).fma(AssemblyRig.TOOL, normal)).sub(0, AssemblyRig.SHOULDER, 0);
    }

    /** @param view world axes, camera -> pass space */
    void draw(Matrix4f view, Vec3 camera, float partial) {
        Matrix4f pose = new Matrix4f(view).translate((float) (origin.x - camera.x), (float) (origin.y - camera.y),
                (float) (origin.z - camera.z));
        boolean built = build != null && build.ready(Util.backgroundExecutor());
        float at = Mth.lerp(partial, shownBefore, shown) / duration;
        if (built) {
            build.draw(at, pose, light);
            Matrix4f lift = new Matrix4f();
            if (build.engine(at, lift)) {
                AssemblyRig.engine(pose, lift, build.tracked(), light);
            }
            float propped = build.propped(at);
            if (propped > 0 && at > 0) {
                build.stands().forEach(top -> layout.hold(pose, top, propped, light));
            }
            build.jobs(at, jobs);
        }
        float away = homing == 0 ? 0 : Mth.clamp((homing - partial) / HOMING, 0, 1);
        away = away * away * (3 - 2 * away);
        Vector3f[] tools = new Vector3f[VehicleAssembly.LANES], normals = new Vector3f[VehicleAssembly.LANES];
        for (int lane = 0; lane < VehicleAssembly.LANES; lane++) {
            boolean working = built && handover == 0;
            tools[lane] = new Vector3f(working ? jobs.get(lane).at() : rests[lane]);
            normals[lane] = new Vector3f(working ? jobs.get(lane).normal() : UP);
            if (away > 0) {
                tools[lane].lerp(left.get(lane).at(), away);
                normals[lane].lerp(left.get(lane).normal(), away).normalize();
            }
        }
        Vector3f[] bases = new Vector3f[VehicleAssembly.ARMS];
        for (int lane = 0; lane < VehicleAssembly.ARMS; lane++) {
            Vector3f tool = tools[lane], normal = normals[lane];
            bases[lane] = base(lane, tool, normal);
            AssemblyRig.arm(layout.kit().arm(), pose, bases[lane], tool, normal, Mth.lerp(partial, wheelBefore[lane], wheel[lane]), armLight[lane]);
            AssemblyRig.feeder(layout.kit().feeder(), pose, feeders[lane], armLight[lane]);
        }
        layout.draw(pose, tunnel, built ? build : null, at, bases, light);
        Vector3f hook = tunnel.invert(new Matrix4f())
                .transformPosition(tools[VehicleAssembly.CRANE]);
        AssemblyRig.crane(pose, layout, tunnel, hook.x, hook.y, hook.z, light);
    }
}
