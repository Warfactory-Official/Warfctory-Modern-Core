package com.norwood.wfcore.integration.combinedassault.rocket.hall;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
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
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Everything stands on or hangs from the hall's blocks. Coordinates: column, row, slice of {@link RocketHall#slices}. */
public class RocketHallRenderer implements BlockEntityRenderer<RocketHallMachine> {

    private static final int VIEW_DISTANCE = 256;
    private static final float OFF = 0.005F;
    private static final int GATE = 2;
    private static final float HALF_TURN = (float) Math.PI;
    private static final String[] SIDES = {"l", "r"};

    /** A model with some of its root nodes left out. */
    private static final class Piece {

        private final MachineModel asset;
        private final Set<String> without;
        private GemRenderGltfModel posed;
        private Matrix4f[] palette;

        private Piece(String name, String... without) {
            asset = new MachineModel(WFCore.id("model/hall_" + name + ".glb"));
            this.without = Set.of(without);
        }

        @Nullable
        private GemRenderGltfModel model() {
            GemRenderGltfModel model = asset.model();
            if (model != null && model != posed) {
                Matrix4f[] rest = model.restPalette();
                NodeTable nodes = model.layout().nodeTable();
                for (int slot = 0; slot < nodes.nodeCount(); slot++) {
                    if (without.contains(nodes.nodeName(slot))) {
                        rest[slot].zero().m33(1);
                    }
                }
                palette = rest;
                posed = model;
            }
            return model;
        }
    }

    private record Placed(Piece piece, float x, float y, float z, float yaw) {

        private Placed(Piece piece, float x, float y, float z) {
            this(piece, x, y, z, 0);
        }
    }

    private static final Piece RUNWAY_BAY = new Piece("runway", "rail_end", "stop"), RUNWAY_END = new Piece("runway", "rail_bay", "stop"),
            RUNWAY_STOP = new Piece("runway", "rail_bay", "rail_end");
    private static final Piece RAIL_BAY = new Piece("walkway_rail", "rail_gate", "rail_end", "rail_cap"), RAIL_GATE = new Piece("walkway_rail", "rail_bay", "rail_end", "rail_cap"),
            RAIL_END = new Piece("walkway_rail", "rail_bay", "rail_gate", "rail_cap"), RAIL_CAP = new Piece("walkway_rail", "rail_bay", "rail_gate", "rail_end");
    private static final Piece STAIR = new Piece("stair");
    private static final Piece[] WALL = {new Piece("wall_a"), new Piece("wall_b"), new Piece("wall_c")};
    private static final Piece WALL_START = new Piece("wall_end", "end"), WALL_END = new Piece("wall_end", "start");
    private static final Piece LAMP_OPEN = new Piece("floodlight_column"), LAMP_WALL = new Piece("floodlight_column", "clamp"), LAMP_ROOF = new Piece("floodlight_roof");

    private static final List<List<Placed>> HALLS = new ArrayList<>();

    static {
        for (int bays = RocketHall.SOYUZ_BAYS; bays <= RocketHall.MOST_BAYS; bays++) {
            HALLS.add(furnish(bays));
        }
    }

    public RocketHallRenderer(BlockEntityRendererProvider.Context context) {}

    private static List<Placed> furnish(int bays) {
        List<Placed> out = new ArrayList<>();
        float last = bays * RocketHall.BAY, length = last + 1;
        for (int bay = 0; bay <= bays; bay++) {
            float z = bay * RocketHall.BAY;
            boolean end = bay == bays;
            for (float x : new float[] {1.5F, 17.5F}) {
                out.add(new Placed(end ? RUNWAY_END : RUNWAY_BAY, x, 13, z));
            }
            out.add(new Placed(end ? RAIL_END : bay == GATE ? RAIL_GATE : RAIL_BAY, 16, 5 + OFF, z));
            if (!end) {
                out.add(new Placed(WALL[bay % WALL.length], 18 - OFF, 1 + OFF, z));
            }
            out.add(new Placed(LAMP_OPEN, 1, 11.3F, z + 0.5F));
            out.add(new Placed(LAMP_WALL, 18, 11.3F, z + 0.5F, HALF_TURN));
            out.add(new Placed(LAMP_ROOF, 5.5F, 15, z + 0.5F));
            out.add(new Placed(LAMP_ROOF, 13.5F, 15, z + 0.5F));
        }
        for (float x : new float[] {1.5F, 17.5F}) {
            out.add(new Placed(RUNWAY_STOP, x, 13, OFF));
            out.add(new Placed(RUNWAY_STOP, x, 13, length - 0.25F - OFF));
        }
        out.add(new Placed(RAIL_CAP, 16, 5 + OFF, OFF));
        out.add(new Placed(RAIL_CAP, 16, 5 + OFF, length - 0.125F - OFF));
        out.add(new Placed(STAIR, 16, 1 + OFF, 19.3125F));
        out.add(new Placed(WALL_START, 18 - OFF, 1 + OFF, 0));
        out.add(new Placed(WALL_END, 18 - OFF, 1 + OFF, last));
        return List.copyOf(out);
    }

    @Override
    public void render(RocketHallMachine hall, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!hall.isFormed()) {
            return;
        }
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-hall.along().toYRot()));
        pose.translate(0.5 - RocketHall.WIDTH, -1.5, -0.5);
        int[] lit = new int[hall.bays() * RocketHall.BAY + 1];
        for (Placed placed : HALLS.get(hall.bays() - RocketHall.SOYUZ_BAYS)) {
            GemRenderGltfModel model = placed.piece.model();
            if (model == null) {
                continue;
            }
            int slice = Mth.clamp(Mth.floor(placed.z) + 1, 0, lit.length - 1);
            Matrix4f at = new Matrix4f(pose.last().pose()).translate(placed.x, placed.y, placed.z).rotateY(placed.yaw);
            DirectRenderer.submitPalette(model, placed.piece.palette, null, at, light(hall, lit, slice), OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, DirectPass.LEVEL,
                    VariantUv.NONE, TextureSlots.NONE, DrawLook.BODY, Paint.NONE, model.paintReference(), null);
        }
        moving(hall, partialTick, new Matrix4f(pose.last().pose()), lit);
        pose.popPose();
    }

    private static int light(RocketHallMachine hall, int[] lit, int slice) {
        if (lit[slice] == 0) {
            lit[slice] = LevelRenderer.getLightColor(hall.getLevel(), hall.cell(slice, RocketHall.HEIGHT / 2, RocketHall.WIDTH / 2));
        }
        return lit[slice];
    }

    private static int lightAt(RocketHallMachine hall, int[] lit, double z) {
        return light(hall, lit, Mth.clamp(Mth.floor(z), 0, lit.length - 1));
    }

    private static void moving(RocketHallMachine hall, float partialTick, Matrix4f at, int[] lit) {
        HallProgram program = HallProgram.BUILD;
        HallRig.View view = hall.view();
        HallProgram.Rig rig = hall.rig(partialTick);
        program.stands.forEach((key, stands) -> {
            if (!key.startsWith(HallProgram.TOP) || key.equals(HallProgram.key(HallProgram.TOP, view.top()))) {
                for (HallProgram.Stand stand : stands) {
                    HallMovingParts.stand(at, lightAt(hall, lit, stand.z()), stand, 1 + OFF);
                }
            }
        });

        Vec3 off = view.off();
        Vec3 a = rig.a().add(off.scale(rig.aCar())), b = rig.b().add(off.scale(rig.bCar()));
        String slot = rig.load();
        Vec3 nose = view.group().isEmpty() ? new Vec3(0, 0, -1) : program.stored(view.group()).nose();
        Entity load = slot.isEmpty() ? null : hall.getLevel().getEntity(view.load());
        if (load != null) {
            Vec3 part = HallFrame.of(hall).hall(load.getPosition(partialTick));
            if (!rig.aLoad().isEmpty()) {
                a = part.add(0, rig.aDrop() + program.bridle, -program.slingGrab(view.group()));
            } else {
                b = part.add(nose.scale(program.grab)).add(HallRig.eye(rig.tilt(), nose)).add(0, program.eyeHook, 0);
            }
        }
        HallMovingParts.crane(at, lightAt(hall, lit, a.z), a, rig);
        HallMovingParts.crane(at, lightAt(hall, lit, b.z), b, null);
        for (String side : SIDES) {
            boolean held = rig.frame().equals(side);
            Vec3 origin = held ? HallRig.frameOrigin(b, rig.tilt(), nose) : program.park(side);
            HallMovingParts.frame(at, lightAt(hall, lit, origin.z), side, origin, held ? HallRig.frameTurn(rig.tilt(), nose) : new Quaternionf());
        }
    }

    @Override
    public boolean shouldRenderOffScreen(RocketHallMachine hall) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    @Override
    public AABB getRenderBoundingBox(RocketHallMachine hall) {
        return hall.bounds();
    }
}
