package com.norwood.wfcore.gunworks.client;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.gunworks.MagazineLane;
import com.norwood.wfcore.gunworks.MagazinePackerMachine;
import com.norwood.wfcore.gunworks.MagazinePackerMachine.Status;
import com.norwood.wfcore.screen.client.Panel;
import com.wf.gemrender.direct.DirectPass;
import com.wf.gemrender.direct.DirectRenderer;
import com.wf.gemrender.direct.DrawLook;
import com.wf.gemrender.direct.TextureSlots;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.gltf.GltfPose;
import com.wf.gemrender.gltf.NodeTable;
import com.wf.gemrender.texture.Paint;
import com.wf.gemrender.texture.VariantUv;
import com.wf.wflib.ammo.api.Ammo;
import com.wf.wflib.ammo.api.client.AmmoModels;
import com.wf.wflib.carry.api.client.CarryLook;
import com.wf.wflib.magazine.api.MagContents;
import com.wf.wflib.magazine.api.MagFill;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Places as in tools/magazine_packer_model.py. */
public class MagazinePackerRenderer implements BlockEntityRenderer<MagazinePackerMachine> {

    private static final MachineModel RIG = new MachineModel(WFCore.id("model/magazine_packer.glb"));
    private static final MonitorDisplay<MagazinePackerMachine> DISPLAY = new MonitorDisplay<>("magazine_packer", MagazinePackerMachine.class,
            MagazinePackerRenderer::paint);
    private static final int VIEW_DISTANCE = 64;
    private static final float LANE_Z = -0.08F, LANE_Y = 1.12F, PITCH = 0.108F, HEAD_X = 0.828F;
    private static final float BELT_X = -0.95F, BELT_Y = 1.05F, BOX_FROM = -0.42F, BOX_AWAY = 0.62F;
    /** Rounds in a can, over its foot: none, full. */
    private static final float CAN_LOW = 0.03F, CAN_FULL = 0.19F;
    private static final float LIFT = 0.1F, GUIDE = 0.16F, SPACING = 2.1F, DEFAULT_HEIGHT = 0.2F, FEED_SPEED = 0.35F;
    private static final Vector3f[] ROLLERS = { new Vector3f(BELT_X, 1.77F, 0.5F), new Vector3f(BELT_X, 1.95F, 0.5F) };
    private static final int BELT_STEPS = 48;
    /** Hopper: middle, top of the pile full and empty, its width empty. */
    private static final float HOPPER_Z = 0.95F, PILE = 2.35F, PILE_LOW = 2.03F, PILE_THIN = 0.2F;
    private static final Map<GemRenderGltfModel, Matrix4f[]> ROUNDS = new WeakHashMap<>();

    public MagazinePackerRenderer(BlockEntityRendererProvider.Context context) {}

    @Nullable
    private static CarryLook.Load look(ItemStack stack) {
        if (!stack.isEmpty()) {
            for (CarryLook look : CarryLook.LOOKS.values()) {
                CarryLook.Load load = look.load(stack);
                if (load != null) {
                    return load;
                }
            }
        }
        return null;
    }

    private static float height(@Nullable CarryLook.Load load) {
        return load == null || load.front().y() >= 0 ? DEFAULT_HEIGHT : -2 * load.front().y();
    }

    /** Stands on {@code y}. */
    private static void stand(PoseStack pose, MultiBufferSource buffers, @Nullable CarryLook.Load load, float x, float y, float z, float yaw, int light) {
        if (load == null) {
            return;
        }
        pose.pushPose();
        pose.translate(x, y + height(load), z);
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        load.body().draw(pose, buffers, light, false);
        pose.popPose();
    }

    private static void round(GemRenderGltfModel model, Matrix4f at, int light) {
        Matrix4f[] palette = ROUNDS.computeIfAbsent(model, made -> {
            NodeTable table = made.layout().nodeTable();
            float[] rest = table.newScratch();
            table.resetToRest(rest);
            Matrix4f[] posed = made.newPalette();
            GltfPose.evaluate(made.layout(), rest, posed, made.morphs(), null, new GltfPose.Scratch());
            return posed;
        });
        DirectRenderer.submitPalette(model, palette, null, at, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, DirectPass.LEVEL, VariantUv.NONE,
                TextureSlots.NONE, DrawLook.BODY, Paint.NONE, 0, null);
    }

    @Override
    public void render(MagazinePackerMachine packer, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!packer.isFormed()) {
            return;
        }
        int lit = LevelRenderer.getLightColor(packer.getLevel(), packer.cell(0, 1, 0));
        Direction front = packer.getFrontFacing();
        ItemStack loading = packer.getLoading();
        MagazineLane lane = packer.getLane();
        boolean works = packer.getStatus() == Status.PACKING;
        CarryLook.Load now = look(loading.isEmpty() ? packer.getLast() : loading);
        boolean box = MagazinePackerMachine.isBox(loading.isEmpty() ? packer.getLast() : loading);
        float mouth = height(now), phase = lane.phase(partialTick), belt = lane.belt.at(partialTick), pile = lane.pile.at(partialTick);
        float can = lane.can(partialTick), stock = Mth.lerp(lane.canLeft(), CAN_LOW, CAN_FULL);
        boolean fills = can == 0;
        float headY = LANE_Y + (box ? DEFAULT_HEIGHT : mouth) + LIFT * lane.lift.at(partialTick);
        float time = (packer.getLevel().getGameTime() % 24000 + partialTick) * FEED_SPEED;

        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - front.toYRot()));
        GemRenderGltfModel model = RIG.model();
        if (model != null) {
            Matrix4f[] palette = model.newPalette();
            NodeTable nodes = model.layout().nodeTable();
            for (int slot = 0; slot < palette.length; slot++) {
                Matrix4f m = palette[slot].identity();
                switch (nodes.nodeName(slot)) {
                    case "chain" -> m.translation((phase - 1) * PITCH, 0, 0);
                    case "head" -> m.translation(0, headY, 0);
                    case "roller0" -> m.translation(ROLLERS[0]).rotateX(works && belt > 0 ? fills ? time : -time : 0);
                    case "roller1" -> m.translation(ROLLERS[1]).rotateX(works && belt > 0 ? fills ? -time : time : 0);
                    case "can" -> can(m, can);
                    case "fill" -> can(m, can).translate(0, stock, 0);
                    case "pile" -> {
                        float wide = Mth.lerp(pile, PILE_THIN, 1);
                        m.translation(HEAD_X, Mth.lerp(pile, PILE_LOW, PILE), HOPPER_Z).scale(wide, 1, wide).translate(-HEAD_X, -PILE, -HOPPER_Z);
                    }
                    default -> {}
                }
            }
            DirectRenderer.submitPalette(model, palette, null, new Matrix4f(pose.last().pose()), lit, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF,
                    DirectPass.LEVEL, VariantUv.NONE, TextureSlots.NONE, DrawLook.BODY, Paint.NONE, model.paintReference(), null);
        }
        for (MagazineLane.Mag mag : lane.line()) {
            stand(pose, buffers, look(mag.stack()), HEAD_X + mag.at(partialTick) * PITCH, LANE_Y, LANE_Z, 180, lit);
        }
        stand(pose, buffers, look(lane.gone()), BELT_X, BELT_Y, LANE_Z + lane.boxOut(partialTick) * BOX_AWAY, 90, lit);
        stand(pose, buffers, look(lane.box()), BELT_X + (1 - lane.boxIn(partialTick)) * BOX_FROM, BELT_Y, LANE_Z, 90, lit);
        ItemStack filled = loading.isEmpty() || MagFill.contents(loading).runs().isEmpty() ? packer.getLast() : loading;
        if (!filled.isEmpty() && !MagFill.contents(filled).runs().isEmpty()) {
            ResourceLocation kind = MagFill.contents(filled).runs().getLast().round();
            float fed = works && !loading.isEmpty() ? Mth.frac(time) : 0;
            if (pile > 0) {
                guide(pose, kind, headY, box ? 0 : fed, lit);
            }
            if (belt > 0) {
                float runs = works ? Mth.frac(time) : 0;
                belt(pose, kind, fills ? mouth : stock, fills ? runs : 1 - runs, belt, lit);
            }
        }
        DISPLAY.draw(pose, buffers, packer, MagazinePackerMachine.MONITOR_SIDE, MagazinePackerMachine.MONITOR_UP, MagazinePackerMachine.MONITOR_BACK);
        pose.popPose();
    }

    private static Matrix4f can(Matrix4f m, float at) {
        return m.translation(BELT_X + (1 - Math.min(1, at)) * BOX_FROM, BELT_Y, LANE_Z + Math.max(0, at - 1) * BOX_AWAY);
    }

    /** Rounds between the head's fingers. */
    private static void guide(PoseStack pose, ResourceLocation kind, float mouth, float phase, int light) {
        GemRenderGltfModel round = AmmoModels.cartridge(kind);
        if (round == null) {
            return;
        }
        float gap = AmmoModels.casingRadius(kind) * SPACING;
        for (int k = 0; (k + 1 - phase) * gap < GUIDE; k++) {
            Matrix4f at = new Matrix4f(pose.last().pose()).translate(HEAD_X, mouth + (k + 1 - phase) * gap, LANE_Z).rotateY(Mth.PI);
            round(round, at.translate(0, 0, -half(kind)), light);
        }
    }

    private static float half(ResourceLocation kind) {
        return Ammo.calibre(Ammo.variant(kind).calibre()).overallMm() / 2000;
    }

    /** @param out how much of it hangs down from the rollers, 0..1 */
    private static void belt(PoseStack pose, ResourceLocation kind, float mouth, float phase, float out, int light) {
        GemRenderGltfModel round = AmmoModels.cartridge(kind);
        if (round == null) {
            return;
        }
        float gap = AmmoModels.casingRadius(kind) * SPACING, half = half(kind);
        // over the top roller, down into the box
        Vector3f from = new Vector3f(BELT_X, BELT_Y + mouth, LANE_Z), over = new Vector3f(BELT_X, 2.02F, 0.35F), to = new Vector3f(BELT_X, 1.8F, 0.75F);
        Vector3f at = new Vector3f(), before = new Vector3f(from);
        float along = 0, due = (1 - phase) * gap;
        for (int k = 1; k <= BELT_STEPS; k++) {
            float t = k / (float) BELT_STEPS;
            boolean hangs = t > 1 - out;
            at.set(from).lerp(over, t).lerp(new Vector3f(over).lerp(to, t), t);
            float step = at.distance(before);
            while (along + step >= due) {
                if (hangs) {
                    Vector3f p = new Vector3f(before).lerp(at, (due - along) / step);
                    round(round, new Matrix4f(pose.last().pose()).translate(p).rotateY(Mth.HALF_PI).translate(0, 0, -half), light);
                }
                due += gap;
            }
            along += step;
            before.set(at);
        }
    }

    private static void paint(Panel panel, MagazinePackerMachine packer) {
        ItemStack loading = packer.getLoading();
        Status status = packer.getStatus();
        int in = 0, all = 0;
        if (!loading.isEmpty()) {
            MagContents contents = MagFill.contents(loading);
            in = contents.total();
            all = contents.capacity(MagFill.magazine(loading).perLink());
        }
        float share = all == 0 ? 0 : (float) in / all;
        panel.well(4, 15, 92, 40);
        panel.text(8, 19, I18n.get("wfcore.packer.screen.rounds"), Panel.CYAN);
        panel.text(8, 31, all == 0 ? "--" : in + "/" + all, Panel.LIME);
        panel.bar(8, 42, 84, 8, share, Panel.AMBER);
        panel.well(4, 59, 92, 18);
        panel.text(8, 64, I18n.get("wfcore.packer.screen.waiting"), Panel.CYAN);
        panel.right(92, 64, Integer.toString(packer.getWaiting()), Panel.LIME);
        panel.well(4, 81, 92, 18);
        panel.text(8, 86, I18n.get("wfcore.packer.screen.packed"), Panel.CYAN);
        panel.right(92, 86, Integer.toString(packer.getPacked()), Panel.LIME);
        panel.gauge(108, 26, 40, 58, I18n.get("wfcore.packer.screen.magazine"), MonitorDisplay.percent(share) + "%", share, 0, Panel.AMBER);
        MonitorDisplay.state(panel, status.key(), switch (status) {
            case PACKING -> Panel.GREEN;
            case NO_MAGAZINE -> Panel.GREY;
            case NO_ROUNDS, OUTPUT_FULL -> Panel.YELLOW;
            case NO_POWER -> Panel.RED;
        });
    }

    @Override
    public boolean shouldRenderOffScreen(MagazinePackerMachine packer) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    @Override
    public AABB getRenderBoundingBox(MagazinePackerMachine packer) {
        return new AABB(packer.getBlockPos()).inflate(3, 0, 3).expandTowards(0, 2, 0);
    }
}
