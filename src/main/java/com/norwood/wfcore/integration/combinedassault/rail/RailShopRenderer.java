package com.norwood.wfcore.integration.combinedassault.rail;

import java.util.function.BiConsumer;
import java.util.function.Supplier;

import net.minecraft.Util;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.gregtechceu.gtceu.api.machine.trait.recipe.RecipeLogic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.assembly.AssemblyRig;
import com.norwood.wfcore.client.render.assembly.WorkshopSounds;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.integration.combinedassault.VehicleGate;
import com.wf.combinedassault.rail.station.Hoisting;
import com.wf.combinedassault.rail.station.client.StationLook;
import com.wf.combinedassault.rail.station.client.StationRenderer;
import com.wf.combinedassault.render.fx.WorkshopFx;
import com.wf.combinedassault.render.gem.CarAssembly;
import com.wf.combinedassault.render.gem.VehicleAssembly.Work;
import com.wf.gemrender.direct.DirectPass;
import com.wf.gemrender.direct.DirectRenderer;
import com.wf.gemrender.direct.DrawLook;
import com.wf.gemrender.direct.TextureSlots;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.gltf.NodeTable;
import com.wf.gemrender.texture.Paint;
import com.wf.gemrender.texture.VariantUv;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The hall with its arms and the car they are building. */
final class RailShopRenderer extends StationRenderer<RailShopMachine> {

    /** Of a car over its track block. */
    private static final double STANDS = 0.36;
    private static final float FLOOR = (float) -STANDS;

    private static final MachineModel ARM = model("arm"), MAST = model("mast"), LIFT = model("lift"), STILL = model("floor"),
            STRAP = model("strap");
    /** Of tools/rail_shop_models.py: middle tube's top with the foot at its lowest, that foot. */
    private static final float TUBE = 1.3F, LOW = 1.4F;
    private static final float WHEEL = Mth.HALF_PI;
    /** Hoist posts from a car's ends, of {@link Hoisting#build}. */
    private static final float OVERHANG = 3;

    RailShopRenderer(Supplier<StationLook<RailShopMachine>> look) {
        super(look);
    }

    private static MachineModel model(String part) {
        return new MachineModel(WFCore.id("model/rail_shop_" + part + ".glb"));
    }

    private static final class Build {

        /** Finished car drawn until its entity stands there, at most this long. */
        private static final int HANDOVER = 40;
        private static final int LATE = 20;
        /** Ticks late made up for by a faster clock, not a jump; that clock. */
        private static final int BEHIND = 200;
        private static final float HURRY = 1.25F;

        private final ResourceLocation id;
        @Nullable
        private final CarAssembly car;
        private final int duration;
        private final WorkshopSounds sounds = new WorkshopSounds();
        private final CarAssembly.Arm arm = new CarAssembly.Arm();
        private float at, before;
        private int handover;

        private Build(ResourceLocation id, RailShopMachine machine) {
            this.id = id;
            duration = machine.duration();
            AABB size = VehicleGate.footprint(id, machine.getSpawnPos(), 0, 1);
            car = CarAssembly.open(id, (ClientLevel) machine.getLevel(), machine.middle(), duration - RailShopMachine.LOWERING, FLOOR, Hoisting.LIFT,
                    Mth.clamp((float) Math.max(size.getXsize(), size.getZsize()) / 2 - OVERHANG, Hoisting.NEAR, Hoisting.FAR));
            at = before = machine.progress();
        }

        private float ticks(float partial) {
            return Mth.lerp(partial, before, at);
        }

        private boolean ready() {
            return car != null && car.ready(Util.backgroundExecutor());
        }

        private void end() {
            sounds.quiet();
            if (car != null) {
                car.release();
            }
        }
    }

    static void tick(RailShopMachine machine, ClientLevel level) {
        Build build = (Build) machine.fx;
        ResourceLocation id = machine.assembled() ? machine.building() : null;
        if (build != null) {
            build.sounds.tick();
        }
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
        boolean ready = build.ready();
        float late = machine.progress() - build.at;
        if (late < -Build.LATE || late > Build.BEHIND) {
            build.at = machine.progress();
        } else if (logic.isWorking() && late > -10 && (ready || build.at > Build.LATE)) {
            build.at = Math.min(build.duration, build.at + (late > 2 ? Build.HURRY : 1));
        }
        if (ready && logic.isWorking()) {
            work(machine, level, build);
        }
    }

    private static void work(RailShopMachine machine, ClientLevel level, Build build) {
        Matrix4f place = place(machine, Vec3.ZERO);
        CarAssembly.Arm arm = build.arm;
        for (int lane = 0; lane < CarAssembly.ARMS; lane++) {
            build.car.arm(lane, build.at, arm);
            // Single precision jitters far out.
            Vec3 at = machine.middle().add(new Vec3(place.transformDirection(new Vector3f(arm.at)))).add(0, STANDS, 0);
            build.sounds.tool(lane, arm.work, at, false);
            if (arm.work == Work.WELD) {
                Vec3 normal = new Vec3(place.transformDirection(new Vector3f(arm.normal)));
                WorkshopFx.weld(level, at.add(normal.scale(0.03)), normal);
            }
        }
    }

    static void end(RailShopMachine machine) {
        if (machine.fx instanceof Build build) {
            build.end();
        }
        machine.fx = null;
    }

    private static Matrix4f place(RailShopMachine machine, Vec3 origin) {
        Vec3 at = machine.middle().add(0, STANDS, 0).subtract(origin);
        return new Matrix4f().translation((float) at.x, (float) at.y, (float) at.z).rotateY(-machine.getSpawnYaw() * Mth.DEG_TO_RAD);
    }

    @Override
    public boolean shouldRenderOffScreen(RailShopMachine machine) {
        return true;
    }

    @Override
    public void render(RailShopMachine machine, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        super.render(machine, partial, pose, buffers, light, overlay);
        if (!machine.assembled()) {
            return;
        }
        Matrix4f at = new Matrix4f(pose.last().pose()).mul(place(machine, Vec3.atLowerCornerOf(machine.getBlockPos())));
        int inside = LevelRenderer.getLightColor(machine.getLevel(), BlockPos.containing(machine.middle().add(0, 3, 0)));
        CarAssembly car = machine.fx instanceof Build build && build.ready() ? build.car : null;
        float ticks = car == null ? 0 : ((Build) machine.fx).ticks(partial);
        if (car != null) {
            car.draw(ticks, machine.hoisting().raised(partial), at, inside);
            car.straps(ticks, bar -> draw(STRAP, at, inside, (node, m) -> m.set(bar)));
        }
        draw(STILL, at, inside, (node, m) -> m.translation(0, FLOOR, 0));
        CarAssembly.Arm arm = new CarAssembly.Arm();
        Vector3f top = new Vector3f();
        for (int lane = 0; lane < CarAssembly.ARMS; lane++) {
            if (car == null) {
                CarAssembly.parked(lane, FLOOR, arm);
            } else {
                car.arm(lane, ticks, arm);
                float along = car.lift(lane, ticks, top) * 0.3F;
                if (along > 0) {
                    draw(LIFT, at, inside, (node, m) -> m.translation(top.x, top.y, top.z + (node.equals("front") ? along : -along)));
                }
            }
            float foot = arm.base.y;
            draw(MAST, at, inside, (node, m) -> m.translation(arm.base.x, switch (node) {
                case "carriage" -> FLOOR;
                case "middle" -> FLOOR + TUBE + (foot - FLOOR - LOW) / 2;
                default -> foot;
            }, arm.base.z));
            AssemblyRig.arm(ARM, at, arm.base, arm.at, arm.normal, arm.tool * WHEEL, inside);
        }
    }

    private static void draw(MachineModel asset, Matrix4f at, int light, BiConsumer<String, Matrix4f> place) {
        GemRenderGltfModel model = asset.model();
        if (model == null) {
            return;
        }
        Matrix4f[] palette = model.newPalette();
        NodeTable nodes = model.layout().nodeTable();
        for (int slot = 0; slot < palette.length; slot++) {
            place.accept(nodes.nodeName(slot), palette[slot].identity());
        }
        DirectRenderer.submitPalette(model, palette, null, new Matrix4f(at), light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, DirectPass.LEVEL,
                VariantUv.NONE, TextureSlots.NONE, DrawLook.BODY, Paint.NONE, model.paintReference(), null);
    }
}
