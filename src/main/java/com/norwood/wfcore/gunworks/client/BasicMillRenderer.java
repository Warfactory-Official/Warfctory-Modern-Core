package com.norwood.wfcore.gunworks.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.gunworks.BasicMillMachine;
import com.norwood.wfcore.gunworks.MillCycle;
import com.wf.gemrender.direct.DirectPass;
import com.wf.gemrender.direct.DirectRenderer;
import com.wf.gemrender.direct.DrawLook;
import com.wf.gemrender.direct.TextureSlots;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.gltf.NodeTable;
import com.wf.gemrender.texture.Paint;
import com.wf.gemrender.texture.VariantUv;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Places as in tools/basic_mill_model.py. */
public class BasicMillRenderer implements BlockEntityRenderer<BasicMillMachine> {

    private static final MachineModel RIG = new MachineModel(WFCore.id("model/basic_mill.glb"));
    private static final int VIEW_DISTANCE = 96;
    private static final float SPINDLE_Y = 2.8F, SPINDLE_Z = -0.2F;
    private static final Workpiece.Blank BLANK = new Workpiece.Blank(0.17F, 0.1275F, 0.1125F, 0.055F, 96);
    /** Foot of the blank, lifted cutter, middle of the vice. */
    private static final float BED = 2.29F, TIP = SPINDLE_Y - 0.36F, VICE = -0.1775F;
    private static final float CUTTER = 0.045F, OPEN = 0.09F, LIFTED = 0.12F, TURN = 1.1F;
    private static final Vector3f FEED_LEFT = place(-1, 1.5F, 0.24F), FEED_RIGHT = place(2, 1.5F, 0.24F), KNEE = place(0.5F, 1.17F, -0.05F),
            CAPSTAN = place(0.92F, 2.62F, 0.8F), SCREW = place(0.5F, 1.75F, -0.09F);
    /** Radians a block of travel, a grip. */
    private static final float FEED = Mth.TWO_PI * 10, QUILL = Mth.TWO_PI * 3, CROSS = Mth.TWO_PI * 10, CLAMP = Mth.TWO_PI * 1.5F;

    public BasicMillRenderer(BlockEntityRendererProvider.Context context) {}

    private static Vector3f place(float x, float y, float z) {
        return new Vector3f(x, y, z).mul(1.5F).add(-0.75F, -0.5F, -0.5F);
    }

    /** Tip of the cutter while it cuts. */
    public static Vec3 tip(BasicMillMachine mill, float job) {
        return Vec3.atBottomCenterOf(mill.getBlockPos()).add(0, height(mill, MillCycle.cut(job)), 0)
                .add(Vec3.atLowerCornerOf(mill.getFrontFacing().getNormal()).scale(-SPINDLE_Z));
    }

    private static float height(BasicMillMachine mill, float cut) {
        return BED + Workpiece.of(mill.getMaking(), BLANK).tip(MillCycle.PATH, cut, CUTTER);
    }

    private static void pose(BasicMillMachine mill, float partialTick, NodeTable nodes, Matrix4f[] palette) {
        float job = mill.getJob(partialTick), plunge = MillCycle.plunge(job);
        boolean loaded = mill.isRunning() || job > 0;
        float slide = -MillCycle.along(job) * BLANK.x(), cross = -MillCycle.across(job) * BLANK.z();
        float quill = plunge == 0 ? LIFTED : Mth.lerp(plunge, LIFTED, height(mill, MillCycle.cut(job)) - TIP);
        float grip = loaded ? MillCycle.grip(job) : 0, jaw = -OPEN * (1 - grip);
        for (int slot = 0; slot < palette.length; slot++) {
            Matrix4f m = palette[slot].identity();
            String name = nodes.nodeName(slot);
            boolean shown = true;
            switch (name) {
                case "body" -> {}
                case "lit" -> shown = mill.isRunning();
                case "quill" -> m.translation(0, quill, 0);
                case "cutter" -> m.translation(0, SPINDLE_Y + quill, SPINDLE_Z).rotateY(-TURN * mill.getTurned(partialTick));
                case "jet" -> {
                    m.translation(0, quill, 0);
                    shown = mill.isRunning() && MillCycle.isCutting(job);
                }
                case "jaw" -> m.translation(slide, 0, cross + jaw);
                case "screw" -> m.translation(SCREW).translateLocal(slide, 0, cross + jaw).rotateZ(CLAMP * grip);
                case "feed_left" -> m.translation(FEED_LEFT).translateLocal(slide, 0, cross).rotateX(FEED * slide);
                case "feed_right" -> m.translation(FEED_RIGHT).translateLocal(slide, 0, cross).rotateX(FEED * slide);
                case "knee" -> m.translation(KNEE).rotateZ(CROSS * cross);
                case "capstan" -> m.translation(CAPSTAN).rotateX(QUILL * quill);
                default -> {
                    m.translation(slide, 0, cross);
                    shown = loaded || name.equals("table");
                }
            }
            if (!shown) {
                m.zero().m33(1);
            }
        }
    }

    @Override
    public void render(BasicMillMachine mill, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!mill.isFormed()) {
            return;
        }
        Direction front = mill.getFrontFacing();
        BlockPos open = mill.cell(0, 2, 0);
        int lit = LevelRenderer.getLightColor(mill.getLevel(), open);
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - front.toYRot()));
        GemRenderGltfModel model = RIG.model();
        if (model != null) {
            Matrix4f[] palette = model.newPalette();
            pose(mill, partialTick, model.layout().nodeTable(), palette);
            DirectRenderer.submitPalette(model, palette, null, new Matrix4f(pose.last().pose()), lit, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF,
                    DirectPass.LEVEL, VariantUv.NONE, TextureSlots.NONE, DrawLook.BODY, Paint.NONE, model.paintReference(), null);
        }
        float job = mill.getJob(partialTick);
        if (mill.isRunning() || job > 0) {
            Workpiece.of(mill.getMaking(), BLANK).draw(MillCycle.PATH, MillCycle.cut(job), new Matrix4f(pose.last().pose())
                    .translate(-MillCycle.along(job) * BLANK.x(), BED, VICE - MillCycle.across(job) * BLANK.z()), lit);
        }
        MillDisplay.DISPLAY.draw(pose, buffers, mill, BasicMillMachine.MONITOR_SIDE, BasicMillMachine.MONITOR_UP, BasicMillMachine.MONITOR_BACK);
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(BasicMillMachine mill) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    @Override
    public AABB getRenderBoundingBox(BasicMillMachine mill) {
        return new AABB(mill.getBlockPos()).inflate(4, 0, 4).expandTowards(0, 5, 0);
    }
}
