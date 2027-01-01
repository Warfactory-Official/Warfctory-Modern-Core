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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.common.machine.MissileFactoryMachine;
import com.wf.wflib.missile.api.MissileItem;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/** The missile one factory is building. Client thread. CA present only. */
final class MissileLine {

    /** Tallest airframe, blocks. */
    private static final int TALLEST = 17;
    /** Fins between the frame posts round the pad, which stand square to it. */
    private static final float TURNED = Mth.HALF_PI / 2;

    final AABB bounds;
    private final BlockPos pad;
    private final BuildClock clock = new BuildClock(MissileFactoryMachine.PROGRESS_STEP);
    private @Nullable MissileBuild build;
    private @Nullable ResourceLocation airframe;
    private int light;

    MissileLine(MissileFactoryMachine machine) {
        pad = machine.padPos();
        bounds = new AABB(pad).inflate(2, 0, 2).expandTowards(0, TALLEST, 0);
    }

    /** Built for the structure as it is now. */
    boolean fits(MissileFactoryMachine machine) {
        return pad.equals(machine.padPos());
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
        int low = LevelRenderer.getLightColor(level, pad), high = LevelRenderer.getLightColor(level, pad.above(4));
        light = LightTexture.pack(Math.max(LightTexture.block(low), LightTexture.block(high)),
                Math.max(LightTexture.sky(low), LightTexture.sky(high)));
    }

    private static @Nullable ResourceLocation airframe(@Nullable GTRecipe recipe) {
        return recipe == null ? null : RecipeHelper.getOutputItems(recipe).stream()
                .filter(stack -> stack.getItem() instanceof MissileItem)
                .map(stack -> ((MissileItem) stack.getItem()).modelId()).findFirst().orElse(null);
    }

    /** @param view world axes, camera -> pass space */
    void draw(Matrix4f view, Vec3 camera, float partial) {
        if (build != null) {
            build.draw(clock.at(partial), new Matrix4f(view).translate((float) (pad.getX() + 0.5 - camera.x),
                    (float) (pad.getY() - camera.y), (float) (pad.getZ() + 0.5 - camera.z)).rotateY(TURNED), light);
        }
    }

    void release() {
        if (build != null) {
            build.release();
        }
        build = null;
        airframe = null;
    }
}
