package com.norwood.wfcore.pipeline.client;

import com.gregtechceu.gtceu.common.block.FluidPipeBlock;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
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
import com.norwood.wfcore.pipeline.PendingRun;
import com.norwood.wfcore.pipeline.PipeLinking;
import com.norwood.wfcore.powerline.PylonWiring;
import com.norwood.wfcore.span.client.Hologram;
import org.jetbrains.annotations.Nullable;

/**
 * Hologram of the run being laid: start end -> aimed end (else the cell an anchor would take).
 * Cyan = would link, red = refused (reason shown), amber = no end aimed. Status recomputed on retarget or
 * every {@link #RECHECK_TICKS}.
 */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class PipeRunPreview {

    private static final int RECHECK_TICKS = 10;

    @Nullable
    private static PendingRun current;
    @Nullable
    private static Level level;
    private static BlockPos start = BlockPos.ZERO;
    @Nullable
    private static FluidPipeBlock pipe;
    private static long expires;

    @Nullable
    private static BlockPos checkedTarget;
    private static long checkedAt;
    @Nullable
    private static Component refusal;

    private PipeRunPreview() {}

    public static void set(Level at, PendingRun run) {
        checkedTarget = null;
        current = run;
        if (!run.active() || !(BuiltInRegistries.BLOCK.get(run.pipe()) instanceof FluidPipeBlock p)) {
            pipe = null;
            return;
        }
        level = at;
        start = run.at();
        pipe = p;
        expires = at.getGameTime() + run.ticksLeft();
    }

    /** Live run start of the local player, or null. */
    @Nullable
    public static PendingRun pending() {
        Level now = Minecraft.getInstance().level;
        return pipe != null && now != null && now == level && now.getGameTime() <= expires ? current : null;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        pipe = null;
        level = null;
    }

    /** = {@code PipeRunVisual#mount}. */
    private static Vec3 mount(Level level, BlockPos end, BlockPos other, Vec3 centre) {
        if (!(level.getBlockState(end).getBlock() instanceof FluidPipeBlock)) return centre;
        return centre.add(Vec3.atLowerCornerOf(PipeLinking.face(end, other).getNormal()).scale(0.5));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        FluidPipeBlock p = pipe;
        Player player = mc.player;
        if (p == null || player == null || mc.level == null || mc.level != level) return;
        if (mc.level.getGameTime() > expires) {
            pipe = null;
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        BlockPos target = null;
        boolean end = false;
        Vec3 to;
        HitResult hit = mc.hitResult;
        if (hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK) {
            end = PipeLinking.endAt(mc.level, bh.getBlockPos());
            target = end ? bh.getBlockPos() : bh.getBlockPos().relative(bh.getDirection());
            to = Vec3.atCenterOf(target);
        } else {
            to = player.getEyePosition(partial).add(player.getViewVector(1).scale(player.blockInteractionRange()));
        }
        if (start.equals(target)) return;

        int length = PipeLinking.length(start, BlockPos.containing(to));
        int colour = Hologram.LOOSE;
        Component label;
        if (end) {
            long now = mc.level.getGameTime();
            if (!target.equals(checkedTarget) || now - checkedAt >= RECHECK_TICKS) {
                checkedTarget = target;
                checkedAt = now;
                refusal = PipeLinking.refusal(mc.level, start, target, p);
                if (refusal == null && !player.getAbilities().instabuild
                        && PylonWiring.count(player.getInventory(), p.asItem()) < length) {
                    refusal = Component.translatable("wfcore.pipeline.need", length, p.getName());
                }
            }
            colour = refusal == null ? Hologram.VALID : Hologram.INVALID;
            label = refusal != null ? refusal
                    : Component.translatable("wfcore.pipeline.preview.cost", length, p.getName());
        } else {
            label = Component.translatable("wfcore.pipeline.preview.loose", length);
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vec3 from = mount(mc.level, start, BlockPos.containing(to), Vec3.atCenterOf(start));
        if (end) to = mount(mc.level, target, start, to);
        Hologram.box(pose.last().pose(), buffers, from, to, p.pipeType.getThickness() / 2 + Hologram.INFLATE,
                end ? length : 0, colour, Hologram.alpha(mc.level.getGameTime(), partial), true);
        Hologram.label(pose, buffers, event.getCamera(), from.lerp(to, 0.5), label, colour);
        pose.popPose();
        Hologram.flush(buffers);
    }
}
