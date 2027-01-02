package com.norwood.wfcore.client.render.assembly;

import com.gregtechceu.gtceu.api.machine.trait.recipe.RecipeLogic;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;

import net.minecraft.Util;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.common.machine.MissileBuildingStructure;
import com.norwood.wfcore.common.machine.MissileFactoryMachine;
import com.wf.combinedassault.render.gem.AircraftAssembly;
import com.wf.wflib.missile.api.MissileItem;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/** One factory's cranes and the missile in its hall. Client thread. CA present only. */
final class MissileLine {

    private static final int[] LIT = {5, 15, 25};
    /** Ticks the crane takes home from a build that was called off. */
    private static final int HOMING = 50;
    /** Ticks the stands take to their places. */
    private static final int ROLLING = 30;
    /** Ticks a build is taken for that was over before it was seen. */
    private static final int UNSEEN = 1200;

    final AABB bounds;
    private final BlockPos controller;
    private final Direction along;
    private final BuildClock clock = new BuildClock(MissileFactoryMachine.PROGRESS_STEP);
    private @Nullable MissileBuild build;
    private @Nullable ResourceLocation airframe;
    private int light;
    private float shown;
    /** The crane as the last build left it. */
    private AircraftAssembly.Bridge left = MissileCrane.at(null, 0);
    private int homing;
    /** Where the stands were, and are going. */
    private List<MissileStand> stood = MissileStand.waiting(), standing = stood;
    private int rolling;
    /** The build is over and its missile on the stands. */
    private boolean whole;
    /** Ticks into the hand-off, run on between two messages; -1 = none. */
    private float handing = -1, handed = -1;
    private @Nullable Object heard;
    /** Of the missile being handed off. */
    private @Nullable Vector3f top;
    private Vector3f to = new Vector3f();

    MissileLine(MissileFactoryMachine machine) {
        controller = machine.getBlockPos();
        along = machine.along();
        bounds = new AABB(machine.cell(0, 0, 0)).minmax(new AABB(machine.cell(MissileBuildingStructure.LENGTH - 1,
                MissileBuildingStructure.HEIGHT - 1, MissileBuildingStructure.WIDTH - 1)));
    }

    /** Built for the structure as it is now. */
    boolean fits(MissileFactoryMachine machine) {
        return along == machine.along();
    }

    void tick(ClientLevel level, MissileFactoryMachine machine) {
        int block = 0, sky = 0;
        for (int slice : LIT) {
            int at = LevelRenderer.getLightColor(level, machine.cell(slice, MissileBuildingStructure.HEIGHT / 2, MissileBuildingStructure.WIDTH / 2));
            block = Math.max(block, LightTexture.block(at));
            sky = Math.max(sky, LightTexture.sky(at));
        }
        light = LightTexture.pack(block, sky);
        homing = Math.max(0, homing - 1);
        rolling = Math.max(0, rolling - 1);
        handOff(machine);
        RecipeLogic logic = machine.getRecipeLogic();
        GTRecipe recipe = logic.isIdle() ? null : logic.getLastUnrolledRecipe();
        ResourceLocation making = airframe(recipe);
        if (!clock.tick(machine.getBuildProgress(), making == null ? 0 : recipe.duration, logic.isWorking())) {
            ResourceLocation lying = airframe(machine.onStands());
            if (lying == null) {
                release();
                return;
            }
            if (build == null || !lying.equals(airframe)) {
                release();
                airframe = lying;
                build = new MissileBuild(lying, UNSEEN);
            }
            whole = true;
            ready(recipe);
            return;
        }
        whole = false;
        // A finished missile stays while the clock holds it, whatever comes next.
        if (making != null && !making.equals(airframe) && (build == null || clock.at(1) < 1)) {
            release();
            airframe = making;
            build = new MissileBuild(making, recipe.duration);
        }
        if (build != null) {
            ready(recipe);
        }
    }

    private void ready(@Nullable GTRecipe recipe) {
        build.ready(Util.backgroundExecutor());
        MissilePlan plan = build.plan();
        if (plan != null && plan.stands != standing) {
            stood = standing;
            standing = plan.stands;
            // Nothing lies on them yet.
            rolling = !whole && recipe != null && clock.at(1) * recipe.duration < ROLLING / 2F ? ROLLING : 0;
        }
    }

    private void handOff(MissileFactoryMachine machine) {
        int tick = machine.handOffTick();
        if (machine.handOffMessage() != heard) {
            heard = machine.handOffMessage();
            // A message is late, never early.
            handing = tick < 0 || handing < 0 || Math.abs(tick - handing) > MissileFactoryMachine.PROGRESS_STEP ? tick : handing;
            handed = handing;
        } else if (handing >= 0) {
            handed = handing;
            handing = Mth.clamp(handing + (machine.handOffBack() ? -1 : 1), 0, MissileFactoryMachine.HAND_OFF);
        }
        to = machine.handOffTo().toVector3f();
    }

    private static @Nullable ResourceLocation airframe(String missile) {
        return !missile.isEmpty() && BuiltInRegistries.ITEM.get(ResourceLocation.parse(missile)) instanceof MissileItem item ? item.modelId() : null;
    }

    private static @Nullable ResourceLocation airframe(@Nullable GTRecipe recipe) {
        return recipe == null ? null : RecipeHelper.getOutputItems(recipe).stream()
                .filter(stack -> stack.getItem() instanceof MissileItem)
                .map(stack -> ((MissileItem) stack.getItem()).modelId()).findFirst().orElse(null);
    }

    /** @param view world axes, camera -> pass space */
    void draw(Matrix4f view, Vec3 camera, float partial) {
        Matrix4f at = new Matrix4f(view).translate((float) (controller.getX() + 0.5 - camera.x),
                (float) (controller.getY() - camera.y), (float) (controller.getZ() + 0.5 - camera.z)).mul(hall(along));
        if (build != null) {
            shown = whole ? 1 : clock.at(partial);
            top = build.top() == null ? top : build.top();
        }
        MissileHoist hoist = handing < 0 || top == null ? MissileHoist.parked() : MissileHoist.at(Mth.lerp(partial, handed, handing), top, to);
        // From then on it is the transporter's.
        if (build != null && (handing < MissileFactoryMachine.SET_DOWN || !whole)) {
            build.draw(shown, whole ? new Matrix4f(at).translate(hoist.load()) : at, light);
        }
        float there = 1 - MissileCrane.away(rolling - partial, ROLLING);
        for (int i = 0; i < standing.size(); i++) {
            MissileStand stand = standing.get(i);
            MissileCrane.draw(at, rolling == 0 || i >= stood.size() ? stand : stood.get(i).to(stand, there), light);
        }
        AircraftAssembly.Bridge crane = MissileCrane.at(build == null ? null : build.plan(), shown);
        MissileCrane.draw(at, homing == 0 ? crane : crane.to(left, MissileCrane.away(homing - partial, HOMING)), hoist, light);
    }

    /** Hall coordinates (column, row, slice) -> blocks from the bottom middle of the controller. */
    static Matrix4f hall(Direction along) {
        return new Matrix4f().rotateY((float) Math.toRadians(-along.toYRot())).translate(0.5F - MissileBuildingStructure.WIDTH, -1, -0.5F);
    }

    void release() {
        if (build != null) {
            left = MissileCrane.at(build.plan(), shown);
            homing = HOMING;
            build.release();
        }
        build = null;
        airframe = null;
    }
}
