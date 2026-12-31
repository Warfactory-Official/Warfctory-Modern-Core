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
import com.wf.combinedassault.render.gem.AircraftAssembly;
import com.wf.combinedassault.render.gem.VehicleAssembly.Work;
import com.wf.combinedassault.vehicle.entity.AbstractVehicle;
import com.wf.gemrender.light.LightSink;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** What one aircraft assembler is building. Client thread. CA present only. */
abstract class AircraftLine {

    // TODO: build clock (HANDOVER, CATCH_UP, progress -> shown) shared with AssemblyLine.
    /** Finished build stays until its vehicle arrives (tryDeploy: every 10 ticks), at most this long. */
    private static final int HANDOVER = 40;
    /** Build shown late (bed freed): share of it caught up a tick. */
    private static final float CATCH_UP = 0.01F;
    /** Ticks after coming into view in which a build under way is taken up where it is. */
    private static final int JOINING = 40;
    /** Ticks a tick, {@link #resumes}. */
    private static final float RESUMING = 2;

    final AABB bounds;
    /** A vehicle in it: the build is over. */
    private final AABB bed;
    final Vec3 middle;
    final float yaw;
    /** Hall axes -> world axes, {@link #middle} at 0. */
    final Matrix4f along;

    @Nullable AircraftAssembly build;
    private @Nullable ResourceLocation vehicle;
    Vec3 origin;
    int duration = 1;
    private int age;
    private int synced;
    /** {@link #synced} run on at the machine's rate. */
    private int reached;
    float shown;
    float shownBefore;
    int handover;
    int light;
    private final List<Vec3> welds = new ArrayList<>();
    final WorkshopSounds sounds = new WorkshopSounds();

    AircraftLine(AABB bed, Vec3 middle, float yaw, AABB bounds) {
        this.bed = bed;
        this.middle = middle;
        this.yaw = yaw;
        this.bounds = bounds;
        origin = middle;
        along = new Matrix4f().rotateY(-yaw * Mth.DEG_TO_RAD);
    }

    /** Built for the structure as it is now. */
    abstract boolean fits(LightGroundVehicleFactoryMachine machine);

    abstract @Nullable AircraftAssembly open(ResourceLocation vehicle, ClientLevel level);

    /** Once a tick while there is something to do; {@link #shown} is up to date. */
    abstract void work(ClientLevel level, boolean running);

    /** A build found under way goes on from there instead of being run through. */
    boolean resumes() {
        return false;
    }

    AssemblyRig.Kit kit() {
        return AssemblyRig.STEEL;
    }

    /** The build is about to go. */
    void home() {}

    final boolean ready() {
        return build != null && build.ready(Util.backgroundExecutor());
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
        light = light(level, new Vector3f(0, 1.5F, 0), new Vector3f(0, 3.5F, 0));
        welds.clear();
        sounds.tick();
        shownBefore = shown;
        age++;
        boolean running = logic.isWorking();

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
            shown = duration;
            home();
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
            origin = Vec3.atBottomCenterOf(machine.getSpawnPos(making));
            build = open(making, level);
            shown = shownBefore = resumes() || age <= JOINING || progress <= duration * CATCH_UP * 4 ? progress : 0;
        }
        reached = progress;
        if (!ready()) {
            return;
        }
        float late = progress - shown;
        shown = Mth.clamp(late > 4 ? shown + Math.min(late, resumes() ? RESUMING : Math.max(1.5F, duration * CATCH_UP))
                : shown + (running ? 1 + 0.1F * (late - 1) : 0.3F * late), 0, duration);

        work(level, running);
    }

    /** {@code key}: per arm. */
    final void hear(int key, AircraftAssembly.Arm arm) {
        sounds.tool(key, arm.work(), world(arm.at()), false);
    }

    /** {@code key}: per hoist, apart from the arms'. */
    final void hear(int key, AircraftAssembly.Bridge bridge) {
        sounds.tool(key, bridge.loaded() ? Work.CARRY : Work.MOVE, world(bridge.hook()), true);
    }

    final void weld(ClientLevel level, AircraftAssembly.Arm arm) {
        Vec3 point = world(arm.at()), normal = new Vec3(along.transformDirection(new Vector3f(arm.normal())));
        WorkshopFx.weld(level, point.add(normal.scale(0.03)), normal);
        welds.add(point.add(normal.scale(0.15)));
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

    final Vec3 world(Vector3f at) {
        return middle.add(new Vec3(along.transformPosition(new Vector3f(at))));
    }

    final int light(ClientLevel level, Vector3f a, Vector3f b) {
        int one = LevelRenderer.getLightColor(level, BlockPos.containing(world(a)));
        int two = LevelRenderer.getLightColor(level, BlockPos.containing(world(b)));
        return LightTexture.pack(Math.max(LightTexture.block(one), LightTexture.block(two)),
                Math.max(LightTexture.sky(one), LightTexture.sky(two)));
    }

    void lights(LightSink sink, long time) {
        for (Vec3 weld : welds) {
            float flicker = 0.55F + 0.45F * Mth.sin(time * 0.071F + (float) weld.x * 9) * Mth.sin(time * 0.043F);
            sink.point(weld.x, weld.y, weld.z, 5, 0xA8C8FF, 0.7F * flicker, false);
        }
    }

    static Matrix4f at(Matrix4f view, Vec3 camera, Vec3 place) {
        return new Matrix4f(view).translate((float) (place.x - camera.x), (float) (place.y - camera.y), (float) (place.z - camera.z));
    }

    /** @param view world axes, camera -> pass space */
    abstract void draw(Matrix4f view, Vec3 camera, float partial);

    /** The aircraft so far and what holds it. */
    final void drawBuild(Matrix4f view, Vec3 camera, Matrix4f pose, float progress) {
        build.draw(progress, at(view, camera, origin), light);
        float up = build.propped(progress);
        if (up > 0) {
            build.jacks().forEach(top -> AircraftHall.jack(kit().jack(), pose, top, up, light));
        }
    }
}
