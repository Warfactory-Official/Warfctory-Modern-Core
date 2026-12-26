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

/** One aircraft assembler's machinery and what it is building. Client thread. CA present only. */
final class AircraftLine {

    // TODO: build clock (HANDOVER, CATCH_UP, progress -> shown) shared with AssemblyLine.
    /** Finished build stays until its vehicle arrives (tryDeploy: every 10 ticks), at most this long. */
    private static final int HANDOVER = 40;
    /** Ticks a tool swap starts ahead of its work; radians a tick. */
    private static final int SWAP = 8;
    private static final float WHEEL = Mth.TWO_PI / 3 / SWAP;
    /** Build shown late (join, bed freed): share of it caught up a tick. */
    private static final float CATCH_UP = 0.01F;
    /** Ticks the machinery takes home from a build that ended or was called off. */
    private static final int HOMING = 50;
    /** Aircraft reach out of the hall's ends. */
    private static final double BEYOND = 7;

    final AABB bounds;
    private final AircraftHall hall;
    private final AABB bed;
    private final Vec3 middle;
    private final float yaw;
    /** Hall axes -> world axes, {@link #middle} at 0. */
    private final Matrix4f along;
    private final AircraftAssembly.Bridge[] idle;

    private @Nullable AircraftAssembly build;
    private @Nullable ResourceLocation vehicle;
    private Vec3 origin;
    private int duration = 1;
    private int synced;
    /** {@link #synced} run on at the machine's rate. */
    private int reached;
    private float shown;
    private float shownBefore;
    private int handover;
    /** Machinery as the last build left it. */
    private AircraftAssembly.Bridge[] left;
    private int homing;
    private final float[][] wheel;
    private final float[][] wheelBefore;
    private final int[] lights;
    private int light;
    private final List<Vec3> welds = new ArrayList<>();

    AircraftLine(LightGroundVehicleFactoryMachine machine, AircraftHall hall) {
        this.hall = hall;
        bed = machine.getClearanceBox();
        middle = new Vec3(bed.getCenter().x, bed.minY, bed.getCenter().z);
        origin = middle;
        yaw = machine.getSpawnYaw();
        along = new Matrix4f().rotateY(-yaw * Mth.DEG_TO_RAD);
        bounds = bed.inflate(BEYOND, 0, BEYOND).setMaxY(bed.minY + Math.max(hall.shop().hi().y, bed.getYsize()) + 1);
        idle = AircraftAssembly.idle(hall.shop());
        left = idle;
        wheel = new float[idle.length][2];
        wheelBefore = new float[idle.length][2];
        lights = new int[idle.length];
    }

    /** Built for the structure as it is now. */
    boolean fits(LightGroundVehicleFactoryMachine machine) {
        return bed.equals(machine.getClearanceBox()) && yaw == machine.getSpawnYaw();
    }

    private void home() {
        if (build != null && build.ready(Util.backgroundExecutor())) {
            left = build.bridges(shown / duration);
            homing = HOMING;
        }
    }

    void release() {
        if (build != null) {
            build.release();
            build = null;
        }
        vehicle = null;
        handover = 0;
        reached = 0;
        shown = shownBefore = 0;
    }

    void tick(ClientLevel level, LightGroundVehicleFactoryMachine machine) {
        RecipeLogic logic = machine.getRecipeLogic();
        light = light(level, new Vector3f(0, 1.5F, 0), new Vector3f(0, 3.5F, 0));
        welds.clear();
        shownBefore = shown;
        for (int b = 0; b < wheel.length; b++) {
            System.arraycopy(wheel[b], 0, wheelBefore[b], 0, 2);
            lights[b] = light(level, new Vector3f(0, 2.5F, idle[b].z()), new Vector3f(0, hall.shop().hi().y - 1.5F, idle[b].z()));
        }
        boolean running = logic.isWorking();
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
            build = AircraftAssembly.open(making, level, origin, yaw, duration, hall.shop(), middle.subtract(origin).toVector3f());
            shown = shownBefore = progress > duration * CATCH_UP * 4 ? 0 : progress;
        }
        reached = progress;
        if (build == null || !build.ready(Util.backgroundExecutor())) {
            return;
        }
        float late = progress - shown;
        shown = Mth.clamp(late > 4 ? shown + Math.min(late, Math.max(1.5F, duration * CATCH_UP))
                : shown + (running ? 1 + 0.1F * (late - 1) : 0.3F * late), 0, duration);

        AircraftAssembly.Bridge[] bridges = build.bridges(shown / duration);
        AircraftAssembly.Bridge[] ahead = build.bridges(Math.min(1, (shown + SWAP) / duration));
        for (int b = 0; b < bridges.length; b++) {
            for (int side = 0; side < 2; side++) {
                float tool = switch (ahead[b].arms()[side].work()) {
                    case MOVE -> wheel[b][side];
                    case CARRY -> 0;
                    case WELD -> Mth.TWO_PI / 3;
                    case SPRAY -> Mth.TWO_PI * 2 / 3;
                };
                wheel[b][side] += Mth.clamp(tool - wheel[b][side], -WHEEL, WHEEL);
                AircraftAssembly.Arm arm = bridges[b].arms()[side];
                if (running && arm.work() == Work.WELD) {
                    Vec3 point = world(arm.at()), normal = new Vec3(along.transformDirection(new Vector3f(arm.normal())));
                    WorkshopFx.weld(level, point.add(normal.scale(0.03)), normal);
                    welds.add(point.add(normal.scale(0.15)));
                }
            }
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

    private Vec3 world(Vector3f at) {
        return middle.add(new Vec3(along.transformPosition(new Vector3f(at))));
    }

    private int light(ClientLevel level, Vector3f a, Vector3f b) {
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

    private static Matrix4f at(Matrix4f view, Vec3 camera, Vec3 place) {
        return new Matrix4f(view).translate((float) (place.x - camera.x), (float) (place.y - camera.y), (float) (place.z - camera.z));
    }

    /** @param view world axes, camera -> pass space */
    void draw(Matrix4f view, Vec3 camera, float partial) {
        Matrix4f pose = at(view, camera, middle).mul(along);
        AircraftAssembly.Bridge[] bridges = idle;
        if (build != null && build.ready(Util.backgroundExecutor())) {
            float progress = Mth.lerp(partial, shownBefore, shown) / duration;
            build.draw(progress, at(view, camera, origin), light);
            float up = build.propped(progress);
            if (up > 0) {
                build.jacks().forEach(top -> AircraftHall.jack(pose, top, up, light));
            }
            if (handover == 0) {
                bridges = build.bridges(progress);
            }
        }
        float away = homing == 0 ? 0 : Mth.clamp((homing - partial) / HOMING, 0, 1);
        away = away * away * (3 - 2 * away);
        hall.rails(pose, light);
        for (int b = 0; b < bridges.length; b++) {
            float[] turn = {Mth.lerp(partial, wheelBefore[b][0], wheel[b][0]), Mth.lerp(partial, wheelBefore[b][1], wheel[b][1])};
            hall.bridge(pose, away > 0 ? bridges[b].to(left[b], away) : bridges[b], turn, lights[b]);
        }
    }
}
