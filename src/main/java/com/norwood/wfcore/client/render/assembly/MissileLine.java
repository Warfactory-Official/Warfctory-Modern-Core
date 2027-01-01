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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.common.machine.MissileBuildingStructure;
import com.norwood.wfcore.common.machine.MissileFactoryMachine;
import com.wf.wflib.missile.api.MissileItem;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The missile one factory is building. Client thread. CA present only. */
final class MissileLine {

    /** The missile's middle in the hall: column, row, slice. As far from the open side as from the deck. */
    static final Vector3f MIDDLE = new Vector3f(4, 3, MissileBuildingStructure.LENGTH / 2F);
    private static final int[] LIT = {5, 15, 25};

    /** Airframe about its middle, +y = nose -> hall coordinates, nose down the hall, -z up. */
    static final Matrix4f LYING = new Matrix4f().translation(MIDDLE).rotateX(Mth.HALF_PI);

    final AABB bounds;
    private final BlockPos controller;
    private final Direction along;
    private final BuildClock clock = new BuildClock(MissileFactoryMachine.PROGRESS_STEP);
    private @Nullable MissileBuild build;
    private @Nullable ResourceLocation airframe;
    private int light;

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
        RecipeLogic logic = machine.getRecipeLogic();
        GTRecipe recipe = logic.isIdle() ? null : logic.getLastUnrolledRecipe();
        ResourceLocation making = airframe(recipe);
        if (!clock.tick(machine.getBuildProgress(), making == null ? 0 : recipe.duration, logic.isWorking())) {
            release();
            return;
        }
        // A finished missile stays while the clock holds it, whatever comes next.
        if (making != null && !making.equals(airframe) && (build == null || clock.at(1) < 1)) {
            release();
            airframe = making;
            build = new MissileBuild(making);
        }
        if (build != null) {
            build.ready(Util.backgroundExecutor());
        }
        int block = 0, sky = 0;
        for (int slice : LIT) {
            int at = LevelRenderer.getLightColor(level, machine.cell(slice, (int) MIDDLE.y, (int) MIDDLE.x));
            block = Math.max(block, LightTexture.block(at));
            sky = Math.max(sky, LightTexture.sky(at));
        }
        light = LightTexture.pack(block, sky);
    }

    private static @Nullable ResourceLocation airframe(@Nullable GTRecipe recipe) {
        return recipe == null ? null : RecipeHelper.getOutputItems(recipe).stream()
                .filter(stack -> stack.getItem() instanceof MissileItem)
                .map(stack -> ((MissileItem) stack.getItem()).modelId()).findFirst().orElse(null);
    }

    /** @param view world axes, camera -> pass space */
    void draw(Matrix4f view, Vec3 camera, float partial) {
        if (build != null) {
            build.draw(clock.at(partial), new Matrix4f(view).translate((float) (controller.getX() + 0.5 - camera.x),
                    (float) (controller.getY() - camera.y), (float) (controller.getZ() + 0.5 - camera.z)).mul(hall(along)).mul(LYING), light);
        }
    }

    /** Hall coordinates (column, row, slice) -> blocks from the bottom middle of the controller. */
    static Matrix4f hall(Direction along) {
        return new Matrix4f().rotateY((float) Math.toRadians(-along.toYRot())).translate(0.5F - MissileBuildingStructure.WIDTH, -1, -0.5F);
    }

    void release() {
        if (build != null) {
            build.release();
        }
        build = null;
        airframe = null;
    }
}
