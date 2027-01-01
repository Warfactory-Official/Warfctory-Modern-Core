package com.norwood.wfcore.reactor.crane.client;

import java.util.List;
import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.reactor.client.ReactorModels;
import com.norwood.wfcore.reactor.client.RodModels;
import com.norwood.wfcore.reactor.crane.CraneMachine;
import com.norwood.wfcore.reactor.crane.Gantry;
import com.norwood.wfcore.screen.ScreenPages;
import com.norwood.wfcore.screen.client.Glass;
import com.norwood.wfcore.screen.client.Terminal;
import com.wf.gemrender.ui.Canvas;
import com.wf.wflib.cam.api.client.FeedPass;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

public class CraneRenderer implements BlockEntityRenderer<CraneMachine> {

    private static final MachineModel TRUCK = model("truck"), STOP = model("stop"), GIRDER = model("girder"), GIRDER_END = model("girder_end"),
            TROLLEY = model("trolley"), MAST_A = model("mast_a"), MAST_B = model("mast_b"), MAST_C = model("mast_c"), GRAB = model("grab"),
            JAW = model("jaw"), ROD = model("rod"), RACK = model("rack");
    private static final MeshKit DESK = new MeshKit(WFCore.id("model/reactor/crane_console_kit.glb"));
    /** Above a runway block: its rail's foot and head, the bridge, the trolley's rail. */
    private static final float FOOT = 1, HEAD = 1.3125F, GIRDERS = 2.25F, TROLLEYS = 3.375F;
    /** Lengths of the mast's tubes that show, and of the outer one's model. */
    private static final float INNER = 3.4F, MIDDLE = 3.2F, OUTER = 3.5F, OVERLAP = 0.3F;
    private static final double READABLE = 10;
    private static final Set<String> MOVING = Set.of("working", "by_hand"), RESTING = Set.of("idle", "waiting");
    /** The camera's monitor, from the middle of the console's floor; its glass from its own middle. */
    private static final float MONITOR_RIGHT = 2.45F, MONITOR_UP = 2.15F, MONITOR_AHEAD = 0.35F, MONITOR_TURN = -30,
            GLASS_WIDE = 1.625F, GLASS_HIGH = 1.21875F, GLASS_UP = 0.0625F, GLASS_OUT = 0.21F;
    private static final CranePainter PAGE = new CranePainter();

    public CraneRenderer(BlockEntityRendererProvider.Context context) {}

    private static MachineModel model(String part) {
        return new MachineModel(WFCore.id("model/reactor/crane_" + part + ".glb"));
    }

    @Override
    public void render(CraneMachine crane, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!crane.isFormed()) return;
        Vec3 origin = Vec3.atLowerCornerOf(crane.getBlockPos());
        Matrix4f world = new Matrix4f(pose.last().pose()).translate((float) -origin.x, (float) -origin.y, (float) -origin.z);
        station(crane, world, buffers);
        if (!FeedPass.active()) glass(crane, origin, pose, buffers);
        Gantry gantry = crane.gantry();
        if (gantry != null) bridge(crane, gantry, world, partialTick, buffers);
    }

    private static int light(CraneMachine crane, Vec3 at) {
        return LevelRenderer.getLightColor(crane.getLevel(), BlockPos.containing(at));
    }

    /** {@code turn} in degrees. */
    private static void draw(MachineModel part, Matrix4f world, Vec3 at, float turn, float stretch, int light) {
        Matrix4f pose = new Matrix4f(world).translate((float) at.x, (float) at.y, (float) at.z).rotateY(turn * Mth.DEG_TO_RAD).scale(1, stretch, 1);
        ReactorModels.draw(part, pose, light, 0xFFFFFFFF, (name, node) -> {});
    }

    private static void station(CraneMachine crane, Matrix4f world, MultiBufferSource buffers) {
        float turn = -crane.getFrontFacing().toYRot();
        Vec3 floor = crane.consoleFloor(), rack = crane.rack();
        int front = light(crane, floor.relative(crane.getFrontFacing(), 1).add(0, 1, 0)), above = light(crane, rack.add(0, 2.1, 0));
        MeshKit.Parts desk = DESK.parts();
        if (desk != null) console(crane, desk, world, floor, turn, front, buffers);
        draw(RACK, world, rack, turn, 1, above);
        for (int slot = 0; slot < 2 * CraneMachine.SIDE; slot++) {
            rod(crane.rod(slot), world, crane.stand(slot), turn, above, buffers);
        }
    }

    private static void console(CraneMachine crane, MeshKit.Parts desk, Matrix4f world, Vec3 floor, float turn, int light, MultiBufferSource buffers) {
        Matrix4f stand = new Matrix4f(world).translate((float) floor.x, (float) floor.y, (float) floor.z).rotateY(turn * Mth.DEG_TO_RAD);
        desk.draw(desk.part("console"), stand, light, 0xFFFFFFFF);
        CompoundTag page = crane.page();
        String state = page.getString("state");
        if (MOVING.contains(state)) lamp(desk, "lamp_green", stand);
        else if (!state.isEmpty() && !RESTING.contains(state)) lamp(desk, "lamp_red", stand);
        if (page.getBoolean("auto")) lamp(desk, "lamp_amber", stand);
        Gantry gantry = crane.gantry();
        for (int i = 0; i < CraneMachine.STICKS.length; i++) {
            float sideways = 0, ahead = 0;
            if (gantry != null && i == 0) {
                Vec3 way = gantry.point(crane.trolley(1) - crane.trolley(0), 0, crane.bridge(1) - crane.bridge(0));
                sideways = tilt(dot(way, crane.viewerRight()));
                ahead = tilt(dot(way, crane.getFrontFacing().getOpposite()));
            } else if (gantry != null) {
                ahead = tilt(crane.drop(1) - crane.drop(0));
            }
            Matrix4f pose = new Matrix4f(stand).translate((float) CraneMachine.STICKS[i], (float) CraneMachine.DESK, (float) CraneMachine.STICK_AT).rotateZ(-sideways).rotateX(-ahead);
            desk.draw(desk.part("stick"), pose, light, 0xFFFFFFFF);
        }
        Matrix4f monitor = new Matrix4f(stand).translate(MONITOR_RIGHT, MONITOR_UP, MONITOR_AHEAD).rotateY(MONITOR_TURN * Mth.DEG_TO_RAD);
        desk.draw(desk.part("monitor"), monitor, light, 0xFFFFFFFF);
        if (gantry != null && watched(floor.relative(crane.viewerRight(), MONITOR_RIGHT).add(0, MONITOR_UP, 0))) {
            CraneCam.draw(crane, monitor.translate(0, GLASS_UP, GLASS_OUT), buffers, GLASS_WIDE, GLASS_HIGH);
        }
    }

    private static void lamp(MeshKit.Parts desk, String lamp, Matrix4f stand) {
        desk.draw(desk.part(lamp), stand, LightTexture.FULL_BRIGHT, 0xFFFFFFFF);
    }

    private static void rod(Item item, Matrix4f world, Vec3 top, float turn, int light, MultiBufferSource buffers) {
        if (item == Items.AIR) return;
        Matrix4f hung = new Matrix4f(world).translate((float) top.x, (float) top.y, (float) top.z).rotateY(turn * Mth.DEG_TO_RAD);
        if (!RodModels.draw(item, hung, Gantry.ROD, light, buffers)) draw(ROD, world, top, turn, Gantry.ROD / 3F, light);
    }

    private static boolean watched(Vec3 at) {
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 way = at.subtract(camera.getPosition());
        return !FeedPass.active() && way.lengthSqr() < READABLE * READABLE && new Vec3(camera.getLookVector()).dot(way.normalize()) > 0.3;
    }

    private static double dot(Vec3 way, Direction direction) {
        return way.x * direction.getStepX() + way.z * direction.getStepZ();
    }

    private static float tilt(double speed) {
        return (float) Math.clamp(speed * 6, -0.45, 0.45);
    }

    private static void bridge(CraneMachine crane, Gantry gantry, Matrix4f world, float partialTick, MultiBufferSource buffers) {
        double bridge = crane.bridge(partialTick), trolley = crane.trolley(partialTick), drop = crane.drop(partialTick), y = gantry.y();
        boolean alongX = gantry.along() == Direction.Axis.X;
        float turn = alongX ? -90 : 0;
        Vec3 over = gantry.point(trolley, y + TROLLEYS, bridge);
        int light = light(crane, over.add(0, 1, 0));
        for (int side : new int[] { gantry.low(), gantry.high() }) {
            boolean high = side == gantry.high();
            draw(STOP, world, gantry.point(side + 0.5, y + FOOT, gantry.from() + 0.25), turn + (alongX ? 180 : 0), 1, light);
            draw(STOP, world, gantry.point(side + 0.5, y + FOOT, gantry.to() + 0.75), turn + (alongX ? 0 : 180), 1, light);
            draw(TRUCK, world, gantry.point(side + 0.5, y + HEAD, bridge), turn + (high ? 180 : 0), 1, light);
            draw(GIRDER_END, world, gantry.point(side + 0.5, y + GIRDERS, bridge), turn + (high ? 0 : 180), 1, light);
        }
        for (int at = gantry.low() + 1; at < gantry.high(); at++) draw(GIRDER, world, gantry.point(at + 0.5, y + GIRDERS, bridge), turn, 1, light);
        draw(TROLLEY, world, over, turn, 1, light);

        double bottom = over.y - 1.6 - drop, inner = bottom + INNER, middle = inner + MIDDLE;
        if (drop > -1.6) draw(MAST_C, world, over.add(0, inner - over.y, 0), turn, 1, light);
        if (inner < over.y + 1) draw(MAST_B, world, over.add(0, middle - over.y, 0), turn, 1, light);
        if (middle < over.y + 1) draw(MAST_A, world, over.add(0, 2, 0), turn, (float) (over.y + 2 - middle + OVERLAP) / OUTER, light);
        Vec3 grab = over.add(0, bottom - 0.1 - over.y, 0);
        int deep = drop > 0 ? light(crane, grab) : light;
        draw(GRAB, world, grab, turn, 1, deep);
        for (int i = 0; i < 3; i++) draw(JAW, world, grab, turn + 120 * i, 1, deep);
        rod(crane.rod(CraneMachine.HELD), world, grab.add(0, -0.75, 0), turn, deep, buffers);
    }

    private static void glass(CraneMachine crane, Vec3 origin, PoseStack pose, MultiBufferSource buffers) {
        Vec3 floor = crane.consoleFloor();
        CompoundTag data = crane.page();
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (data.isEmpty() || !eye.closerThan(floor, READABLE)) return;
        float wide = (float) (2 * CraneMachine.GLASS_HALF), high = (float) (CraneMachine.GLASS_HIGH - CraneMachine.GLASS_LOW);
        float[] pointed = Minecraft.getInstance().player == null ? null : crane.glass(Minecraft.getInstance().player);
        float time = crane.getLevel().getGameTime();
        pose.pushPose();
        pose.translate(floor.x - origin.x, floor.y - origin.y, floor.z - origin.z);
        pose.mulPose(Axis.YP.rotationDegrees(-crane.getFrontFacing().toYRot()));
        pose.translate(0, CraneMachine.GLASS_LOW + high / 2, CraneMachine.GLASS_AT + 0.004);
        Glass.draw(pose, buffers, crane, wide, high, CraneMachine.unitsWide(), CraneMachine.unitsHigh(), pointed != null,
                canvas -> paint(canvas, data, pointed, time));
        pose.popPose();
    }

    private static void paint(Canvas canvas, CompoundTag data, @Nullable float[] pointed, float time) {
        Terminal terminal = new Terminal(canvas, CraneMachine.unitsWide(), CraneMachine.unitsHigh());
        List<ScreenPages.Button> buttons = ScreenPages.buttons(data, terminal.width, terminal.height);
        PAGE.paint(terminal, data, buttons, false, pointed == null ? -1 : ScreenPages.at(buttons, pointed[0], pointed[1]), time);
        Glass.cursor(canvas, pointed);
        canvas.font(null);
    }

    @Override
    public AABB getRenderBoundingBox(CraneMachine crane) {
        return crane.craneBounds();
    }

    @Override
    public boolean shouldRenderOffScreen(CraneMachine crane) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
