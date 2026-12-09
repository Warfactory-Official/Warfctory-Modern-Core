package com.norwood.wfcore.powerline.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.powerline.PendingWire;
import com.norwood.wfcore.powerline.PylonBlockEntity;
import com.norwood.wfcore.powerline.PylonWiring;
import com.norwood.wfcore.powerline.ShieldWire;
import com.norwood.wfcore.powerline.Wire;
import com.norwood.wfcore.span.client.Hologram;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * Hologram of the span being strung: start node -> aimed node, sagged as built. Colours = {@code PipeRunPreview}.
 * Status recomputed on retarget or every {@link #RECHECK_TICKS}.
 */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class PylonWiringPreview {

    private static final int RECHECK_TICKS = 10;
    private static final int MAX_SEGMENTS = 64;
    private static final float MIN_RADIUS = 0.05f;
    private static final float MARKER = 0.2f;

    @Nullable
    private static PendingWire current;
    @Nullable
    private static Level level;
    private static BlockPos start = BlockPos.ZERO;
    private static int startNode;
    @Nullable
    private static Wire wire;
    private static long expires;

    @Nullable
    private static BlockPos checkedCore;
    private static int checkedNode;
    private static long checkedAt;
    @Nullable
    private static Component refusal;

    private PylonWiringPreview() {}

    public static void set(Level at, PendingWire msg) {
        checkedCore = null;
        wire = msg.active() ? Wire.load(msg.wire()) : null;
        current = msg;
        if (wire == null) return;
        level = at;
        start = msg.core();
        startNode = msg.node();
        expires = at.getGameTime() + msg.ticksLeft();
    }

    /** Live stringing start of the local player, or null. */
    @Nullable
    public static PendingWire pending() {
        Level now = Minecraft.getInstance().level;
        return wire != null && now != null && now == level && now.getGameTime() <= expires ? current : null;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        wire = null;
        level = null;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        Wire w = wire;
        Player player = mc.player;
        if (w == null || player == null || mc.level == null || mc.level != level) return;
        long now = mc.level.getGameTime();
        if (now > expires || !(mc.level.getBlockEntity(start) instanceof PylonBlockEntity from)
                || startNode > from.kind().nodes()) {
            wire = null;
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = player.getEyePosition(partial), look = player.getViewVector(partial);
        Vec3 a = from.mount(startNode), b;
        PylonBlockEntity to = null;
        int node = 0;
        HitResult hit = mc.hitResult;
        if (hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos core = PylonWiring.core(mc.level, bh.getBlockPos());
            if (core != null && mc.level.getBlockEntity(core) instanceof PylonBlockEntity p) {
                if (core.equals(start)) return;
                to = p;
                node = w instanceof ShieldWire ? p.kind().nodes() : p.aimedNode(eye, look, false);
                b = p.mount(node);
            } else {
                b = bh.getLocation();
            }
        } else {
            b = eye.add(look.scale(player.blockInteractionRange()));
        }

        int length = Math.max(1, (int) Math.ceil(a.distanceTo(b)));
        float sag = (float) (w.weight() * a.distanceToSqr(b) / (8 * w.strength()));
        int colour = Hologram.LOOSE;
        Component label;
        if (to != null) {
            if (!to.getBlockPos().equals(checkedCore) || node != checkedNode || now - checkedAt >= RECHECK_TICKS) {
                checkedCore = to.getBlockPos();
                checkedNode = node;
                checkedAt = now;
                refusal = PylonWiring.validate(from, startNode, to, node, w);
                if (refusal == null && !player.getAbilities().instabuild
                        && PylonWiring.count(player.getInventory(), w.item()) < length) {
                    refusal = Component.translatable("wfcore.powerline.need", length, w.label());
                }
            }
            colour = refusal == null ? Hologram.VALID : Hologram.INVALID;
            label = refusal != null ? refusal
                    : Component.translatable("wfcore.powerline.preview.cost", length, w.label(),
                            String.format("%.1f", sag));
        } else {
            label = Component.translatable("wfcore.powerline.preview.loose", length);
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = pose.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float alpha = Hologram.alpha(now, partial);
        float r = Math.max(w.radius(), MIN_RADIUS) + Hologram.INFLATE;
        int n = Math.min(length, MAX_SEGMENTS);
        Vec3 prev = a;
        for (int i = 1; i <= n; i++) {
            Vec3 next = point(a, b, sag, (float) i / n);
            Hologram.box(m, buffers, prev, next, r, 0, colour, alpha, false);
            prev = next;
        }
        Hologram.cube(m, buffers, a, MARKER, colour, alpha);
        if (to != null) Hologram.cube(m, buffers, b, MARKER, colour, alpha);
        Hologram.label(pose, buffers, event.getCamera(), point(a, b, sag, 0.5f), label, colour);
        pose.popPose();
        Hologram.flush(buffers);
    }

    /** {@code Span#point} over absolute ends. */
    private static Vec3 point(Vec3 a, Vec3 b, float sag, float t) {
        return a.lerp(b, t).subtract(0, sag * 4f * t * (1f - t), 0);
    }
}
