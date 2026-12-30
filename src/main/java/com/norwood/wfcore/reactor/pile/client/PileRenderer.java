package com.norwood.wfcore.reactor.pile.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.reactor.pile.PileMachine;
import com.norwood.wfcore.reactor.pile.PileShape;
import org.joml.Matrix4f;

/** Timber frame, loaders, fans, control rods and the glow of the outlets. Measures must match {@code pile_kit.glb}. */
public class PileRenderer implements BlockEntityRenderer<PileMachine> {

    private static final MeshKit KIT = new MeshKit(WFCore.id("model/reactor/pile_kit.glb"));
    private static final int WHITE = 0xFFFFFFFF, PLANKS = 4, STRAPS = 3;
    private static final double PUSH_TICKS = 14;
    private static final float TIMBER = 0.4F, PROUD = 0.07F, FAN_SPEED = Mth.PI / 4, ROD_TRAVEL = 0.6F, DRUM_RADIUS = 0.1F, DRUM_Y = 0.62F, DRUM_Z = 0.17F, PRESSED = 0.08F,
            RAM_TRAVEL = 0.3F, LEVER_Z = -0.6F, LEVER_SWING = 1.2F, GLOW = 0.22F;

    public PileRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(PileMachine pile, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!pile.isFormed()) return;
        PileShape shape = pile.shape();
        BlockPos base = pile.at(0, 0, 0).subtract(pile.getBlockPos());
        Matrix4f origin = new Matrix4f(pose.last().pose()).translate(base.getX() + 0.5F, base.getY(), base.getZ() + 0.5F)
                .rotateY((180 - pile.getFrontFacing().toYRot()) * Mth.DEG_TO_RAD).translate(-0.5F, 0, -0.5F);
        double time = pile.getLevel().getGameTime() + partialTick;
        glow(pile, origin, buffers.getBuffer(RenderType.debugQuads()), time);
        MeshKit.Parts kit = KIT.parts();
        if (kit == null) return;
        PileMachine.Animation anim = pile.animation;
        float elapsed = (float) Mth.clamp(time - anim.time, 0, 5);
        anim.time = time;
        float target = pile.getRodPermille() / 1000F;
        anim.rods = Float.isNaN(anim.rods) ? target : Mth.approach(anim.rods, target, elapsed / 60);
        if (pile.isVenting()) anim.fan = (anim.fan + elapsed * FAN_SPEED) % Mth.TWO_PI;
        Direction front = pile.getFrontFacing(), left = front.getCounterClockWise();
        int top = light(pile, pile.at(shape.wide / 2, shape.high + 1, shape.deep / 2)), ahead = light(pile, pile.at(shape.controller, 2, -2));
        kit.draw(kit.shared("frame" + shape.wide + "x" + shape.high + "x" + shape.deep, frame -> timbers(frame, shape)), origin, top, WHITE);
        Matrix4f scram = new Matrix4f(origin).translate(shape.scramX() + 0.5F, shape.scramY() + 0.5F, 0);
        kit.draw(kit.part("scram"), scram, ahead, WHITE);
        kit.draw(kit.part("button"), scram.translate(0, 0, PRESSED * pile.getButton(partialTick)), ahead, WHITE);
        if (anim.seenPush.length != shape.channels()) {
            anim.seenPush = new int[shape.channels()];
            anim.pushedAt = new double[shape.channels()];
            for (int c = 0; c < shape.channels(); c++) anim.seenPush[c] = pile.getPushes(c);
        }
        for (int c = 0; c < shape.channels(); c++) loader(pile, kit, origin, c, time, ahead);
        for (int v = 0; v < shape.vents(); v++) {
            float y = shape.ventY(v) + 0.5F, z = shape.ventZ(v) + 0.5F;
            Matrix4f in = new Matrix4f(origin).translate(0, y, z).rotateY(Mth.HALF_PI);
            int lit = light(pile, pile.ventCell(v).relative(left));
            kit.draw(kit.part("vent"), in, lit, WHITE);
            kit.draw(kit.part("fan"), in.rotateZ(anim.fan), lit, WHITE);
            kit.draw(kit.part("outlet"), new Matrix4f(origin).translate(shape.wide, y, z).rotateY(-Mth.HALF_PI),
                    light(pile, pile.ventCell(v).relative(left.getOpposite(), shape.wide + 1)), WHITE);
        }
        float lift = anim.rods * ROD_TRAVEL;
        for (int d = 0; d < shape.drives(); d++) {
            Matrix4f at = new Matrix4f(origin).translate(shape.driveX(d) + 0.5F, shape.high, shape.driveZ(d) + 0.5F);
            kit.draw(kit.part("drive"), at, top, WHITE);
            kit.draw(kit.part("rod"), new Matrix4f(at).translate(0, lift, 0), top, WHITE);
            kit.draw(kit.part("drum"), at.translate(0, DRUM_Y, DRUM_Z).rotateX(lift / DRUM_RADIUS), top, WHITE);
        }
    }

    /** Timber round every edge but those on the ground. */
    private static void timbers(MeshKit.Parts.Assembly frame, PileShape shape) {
        float w = shape.wide + 2 * PROUD, h = shape.high + PROUD, d = shape.deep + 2 * PROUD;
        for (int side = 0; side < 4; side++) {
            boolean along = side % 2 == 1;
            float run = along ? d : w;
            Matrix4f corner = new Matrix4f().translate(shape.wide / 2F, 0, shape.deep / 2F).rotateY(side * Mth.HALF_PI).translate(-run / 2, 0, -(along ? w : d) / 2);
            for (int i = 0; i < shape.high; i++) {
                float tall = (h - TIMBER) / shape.high;
                frame.put("post" + i % PLANKS, new Matrix4f(corner).translate(0, i * tall, 0).scale(1, tall, 1));
            }
            for (int i = 0; i < STRAPS; i++) frame.put("strap", new Matrix4f(corner).translate(0, 0.6F + i * (shape.high - 1.4F) / (STRAPS - 1), 0));
            frame.put("knot", new Matrix4f(corner).translate(0, h - TIMBER, 0));
            int count = Math.round(run - 2 * TIMBER);
            float wide = (run - 2 * TIMBER) / count;
            for (int i = 0; i < count; i++) {
                frame.put("beam" + i % PLANKS, new Matrix4f(corner).translate(TIMBER + i * wide, h - TIMBER, 0).scale(wide, 1, 1));
            }
        }
    }

    private static void loader(PileMachine pile, MeshKit.Parts kit, Matrix4f origin, int channel, double time, int light) {
        PileMachine.Animation anim = pile.animation;
        if (anim.seenPush[channel] != pile.getPushes(channel)) {
            anim.pushedAt[channel] = time;
            anim.seenPush[channel] = pile.getPushes(channel);
        }
        double t = (time - anim.pushedAt[channel]) / PUSH_TICKS;
        float push = t < 0 || t > 1 ? 0 : (float) (1 - Math.abs(2 * t - 1));
        int argb = tint(pile.getChannelHeat(channel));
        Matrix4f at = new Matrix4f(origin).translate(pile.shape().channelX(channel) + 0.5F, pile.shape().channelY(channel) + 0.5F, 0);
        kit.draw(kit.part("loader"), at, light, argb);
        kit.draw(kit.part("ram"), new Matrix4f(at).translate(0, 0, -RAM_TRAVEL * push), light, argb);
        kit.draw(kit.part("lever"), at.translate(0, 0, LEVER_Z).rotateX(-LEVER_SWING * push).translate(0, 0, -LEVER_Z), light, argb);
    }

    private static void glow(PileMachine pile, Matrix4f origin, VertexConsumer out, double time) {
        float flicker = 0.9F + 0.1F * Mth.sin((float) (time % 1000) * 0.6F), z = pile.shape().deep + 0.005F;
        for (int c = 0; c < pile.shape().channels(); c++) {
            float flux = Mth.clamp(pile.getChannelFlux(c) / 400F, 0, 1);
            if (flux <= 0) continue;
            float hot = Mth.clamp(pile.getChannelHeat(c) / 800F, 0, 1), x = pile.shape().channelX(c) + 0.5F, y = pile.shape().channelY(c) + 0.5F;
            int argb = (int) (190 * flicker * (float) Math.sqrt(flux)) << 24 | 0xFF0000 | (int) Mth.lerp(hot, 180, 50) << 8 | (int) Mth.lerp(hot, 90, 10);
            out.addVertex(origin, x - GLOW, y - GLOW, z).setColor(argb);
            out.addVertex(origin, x + GLOW, y - GLOW, z).setColor(argb);
            out.addVertex(origin, x + GLOW, y + GLOW, z).setColor(argb);
            out.addVertex(origin, x - GLOW, y + GLOW, z).setColor(argb);
        }
    }

    private static int light(PileMachine pile, BlockPos pos) {
        return LevelRenderer.getLightColor(pile.getLevel(), pos);
    }

    private static int tint(int heat) {
        float hot = Mth.clamp((heat - 200) / 600F, 0, 1);
        int cool = (int) Mth.lerp(hot, 255, 90);
        return 0xFFFF0000 | cool << 8 | cool;
    }

    @Override
    public boolean shouldRenderOffScreen(PileMachine pile) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(PileMachine pile) {
        return pile.structureBounds().inflate(1);
    }
}
