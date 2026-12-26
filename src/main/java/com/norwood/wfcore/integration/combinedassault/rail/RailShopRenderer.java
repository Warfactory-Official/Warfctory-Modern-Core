package com.norwood.wfcore.integration.combinedassault.rail;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import net.minecraft.Util;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.gregtechceu.gtceu.api.machine.trait.recipe.RecipeLogic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.wf.combinedassault.rail.station.Hoisting;
import com.wf.combinedassault.rail.station.client.StationLook;
import com.wf.combinedassault.rail.station.client.StationRenderer;
import com.wf.combinedassault.render.fx.WorkshopFx;
import com.wf.combinedassault.render.gem.CarAssembly;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The hall with the car being built in it. */
final class RailShopRenderer extends StationRenderer<RailShopMachine> {

    /** Of a car over its track block. */
    private static final double STANDS = 0.36;

    RailShopRenderer(Supplier<StationLook<RailShopMachine>> look) {
        super(look);
    }

    private static final class Build {

        /** Finished car drawn until its entity stands there, at most this long. */
        private static final int HANDOVER = 40;
        private static final int LATE = 20;

        private final ResourceLocation id;
        @Nullable
        private final CarAssembly car;
        private final int duration;
        private float at, before;
        private int handover;

        private Build(ResourceLocation id, RailShopMachine machine) {
            this.id = id;
            duration = machine.duration();
            car = CarAssembly.open(id, (ClientLevel) machine.getLevel(), machine.middle());
            at = before = machine.progress();
        }

        /** Whole when the body starts down. */
        private float share(float partial) {
            return Mth.clamp(Mth.lerp(partial, before, at) / (duration - RailShopMachine.LOWERING), 0, 1);
        }

        private boolean ready() {
            return car != null && car.ready(Util.backgroundExecutor());
        }
    }

    static void tick(RailShopMachine machine, ClientLevel level) {
        Build build = (Build) machine.fx;
        ResourceLocation id = machine.assembled() ? machine.building() : null;
        if (build != null && !build.id.equals(id)) {
            boolean stands = Hoisting.car(level, machine.middle(), machine.lift(), 0) != null;
            build.before = build.at;
            if (!machine.assembled() || stands || build.at < build.duration - Build.LATE || ++build.handover > Build.HANDOVER) {
                end(machine);
            }
            return;
        }
        if (id == null) {
            return;
        }
        RecipeLogic logic = machine.getRecipeLogic();
        if (build == null) {
            machine.fx = build = new Build(id, machine);
        }
        // Heard every 10 ticks: own clock, pulled to it.
        build.before = build.at;
        float late = machine.progress() - build.at;
        if (Math.abs(late) > Build.LATE) {
            build.at = machine.progress();
        } else if (logic.isWorking() && late > -10) {
            build.at = Math.min(build.duration, build.at + 1);
        }
        if (build.ready() && logic.isWorking()) {
            sparks(machine, level, build);
        }
    }

    private static void sparks(RailShopMachine machine, ClientLevel level, Build build) {
        List<Vector3f> seams = new ArrayList<>();
        build.car.seams(build.share(1), machine.hoisting().raised(1), seams);
        if (!seams.isEmpty()) {
            Vector3f at = place(machine, Vec3.ZERO).transformPosition(seams.get(level.random.nextInt(seams.size())));
            WorkshopFx.weld(level, new Vec3(at), new Vec3(0, 1, 0));
        }
    }

    static void end(RailShopMachine machine) {
        if (machine.fx instanceof Build build && build.car != null) {
            build.car.release();
        }
        machine.fx = null;
    }

    private static Matrix4f place(RailShopMachine machine, Vec3 origin) {
        Vec3 at = machine.middle().add(0, STANDS, 0).subtract(origin);
        return new Matrix4f().translation((float) at.x, (float) at.y, (float) at.z).rotateY(-machine.getSpawnYaw() * Mth.DEG_TO_RAD);
    }

    @Override
    public void render(RailShopMachine machine, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        super.render(machine, partial, pose, buffers, light, overlay);
        if (machine.fx instanceof Build build && build.ready()) {
            Matrix4f at = new Matrix4f(pose.last().pose()).mul(place(machine, Vec3.atLowerCornerOf(machine.getBlockPos())));
            build.car.draw(build.share(partial), machine.hoisting().raised(partial), at,
                    LevelRenderer.getLightColor(machine.getLevel(), BlockPos.containing(machine.middle().add(0, 3, 0))));
        }
    }
}
