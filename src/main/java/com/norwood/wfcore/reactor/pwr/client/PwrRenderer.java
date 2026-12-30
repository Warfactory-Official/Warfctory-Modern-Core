package com.norwood.wfcore.reactor.pwr.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.reactor.pwr.PwrMachine;
import com.norwood.wfcore.reactor.pwr.PwrShape;
import org.joml.Matrix4f;

/** Head, coolant loops, control rod drives and the glow behind the windows. Measures must match {@code pwr_kit.glb}. */
public class PwrRenderer implements BlockEntityRenderer<PwrMachine> {

    private static final MeshKit KIT = new MeshKit(WFCore.id("model/reactor/pwr_kit.glb"));
    private static final int WHITE = 0xFFFFFFFF, ABOVE = 4;
    /** Heights of a vessel tall enough for a whole pump; {@code SHORT}: the least such, others hang it lower. */
    private static final int SHORT = 6, CLAMP_EVERY = 3;
    private static final float HEAD = 0.08F, ROD_TRAVEL = 0.8F, PUMP_RADIANS_PER_TICK = 0.6F, PUMP = 0.42F, PUMP_Y = 3.69F, HOT_FROM = 3.95F, PRESSED = 0.08F;

    public PwrRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(PwrMachine reactor, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!reactor.isFormed()) return;
        PwrShape shape = reactor.shape();
        BlockPos base = reactor.cell(0, 0, 0).subtract(reactor.getBlockPos());
        // x along the front, z to the back, from the front's outer corner
        Matrix4f origin = new Matrix4f(pose.last().pose()).translate(base.getX() + 0.5F, base.getY(), base.getZ() + 0.5F)
                .rotateY((180 - reactor.getFrontFacing().toYRot()) * Mth.DEG_TO_RAD).translate(-0.5F, 0, -0.5F);
        glow(reactor, shape, origin, buffers.getBuffer(RenderType.debugQuads()));
        MeshKit.Parts kit = KIT.parts();
        if (kit == null) return;
        int lit = LevelRenderer.getLightColor(reactor.getLevel(), reactor.cell(shape.wide() / 2, shape.tall(), shape.deep() / 2));
        kit.draw(kit.shared("shell" + shape, shell -> shell(shell, shape)), origin, lit, WHITE);
        kit.draw(kit.part("scram"), new Matrix4f(origin).translate(shape.side() + 0.5F, 0, PRESSED * reactor.getButton(partialTick)), lit, WHITE);
        drives(reactor, shape, kit, origin, lit);
        float time = reactor.getLevel().getGameTime() % 10_000 + partialTick;
        float spin = reactor.readout(PwrMachine.STEAM) > 0 ? time * PUMP_RADIANS_PER_TICK : 0;
        for (int i = 0; i < 4; i++) {
            kit.draw(kit.part("rotor"), new Matrix4f(origin).mul(corner(shape, i)).translate(PUMP, PUMP_Y - lowered(shape), PUMP).rotateY(spin), lit, WHITE);
        }
    }

    private static int lowered(PwrShape shape) {
        return Math.max(0, SHORT - shape.tall());
    }

    /** Frame of an upright edge, x along the wall on its right. */
    private static Matrix4f corner(PwrShape shape, int i) {
        return new Matrix4f().translate(i < 2 ? 0 : shape.wide(), 0, i % 3 == 0 ? 0 : shape.deep()).rotateY(i * Mth.HALF_PI);
    }

    private static void shell(MeshKit.Parts.Assembly shell, PwrShape shape) {
        int roof = shape.tall(), low = lowered(shape);
        for (int i = 0; i < 4; i++) {
            Matrix4f foot = corner(shape, i), top = up(foot, roof);
            shell.put("hip", top).put("elbow", top).put("foot", foot).put("pump", up(foot, -low));
            if (low == 0) shell.put("cold", foot);
            for (int y = 1; y < roof - 1; y++) shell.put("chamfer", up(foot, y));
            for (int y = 0; y < roof - SHORT; y++) {
                shell.put("pipe", up(foot, HOT_FROM + y));
                if (y > 0 && y % CLAMP_EVERY == 0) shell.put("clamp", up(foot, HOT_FROM + y));
            }
            for (int x = 1; x < (i % 2 == 0 ? shape.wide() : shape.deep()) - 1; x++) {
                Matrix4f edge = new Matrix4f(top).translate(x, 0, 0);
                shell.put("slope", edge).put("rim", edge);
            }
        }
        for (int x = 1; x < shape.wide() - 1; x++) {
            for (int z = 1; z < shape.deep() - 1; z++) shell.put("head", new Matrix4f().translate(x, roof, z));
        }
        shell.put("pressurizer", new Matrix4f().translate(shape.wide() / 2F, roof, shape.deep()))
                .put("plate", new Matrix4f().translate(shape.side() + 0.5F, 0, 0));
    }

    private static Matrix4f up(Matrix4f from, float y) {
        return new Matrix4f(from).translate(0, y, 0);
    }

    private static void drives(PwrMachine reactor, PwrShape shape, MeshKit.Parts kit, Matrix4f origin, int light) {
        float raised = (1 - reactor.readout(PwrMachine.ROD) / 100F) * ROD_TRAVEL;
        for (int x = 0; x < shape.insideWide(); x++) {
            for (int z = 0; z < shape.insideDeep(); z++) {
                if (!reactor.controls(x, z)) continue;
                Matrix4f at = new Matrix4f(origin).translate(x + 1.5F, shape.tall() + HEAD, z + 1.5F);
                kit.draw(kit.part("drive"), at, light, WHITE);
                kit.draw(kit.part("rod"), at.translate(0, raised, 0), light, WHITE);
            }
        }
    }

    private static void glow(PwrMachine reactor, PwrShape shape, Matrix4f origin, VertexConsumer out) {
        float power = (float) (1 - Math.exp(-reactor.readout(PwrMachine.HEAT) / 3000.0));
        if (power <= 0.001F) return;
        float heat = Mth.clamp(Math.max(reactor.readout(PwrMachine.CORE), reactor.readout(PwrMachine.HULL)) / 1000F, 0, 1);
        int argb = FastColor.ARGB32.color((int) (40 + 110 * power), (int) (40 + 215 * heat * heat), (int) (170 - 60 * heat), (int) (255 - 200 * heat));
        for (int x = 0; x < shape.wide(); x++) {
            if (!shape.frontGlass(x)) continue;
            pane(out, origin, shape, x, 0.5F, x + 1, 0.5F, argb);
            pane(out, origin, shape, x, shape.deep() - 0.5F, x + 1, shape.deep() - 0.5F, argb);
        }
        for (int back = 0; back < shape.deep(); back++) {
            if (!shape.sideGlass(back)) continue;
            pane(out, origin, shape, 0.5F, back, 0.5F, back + 1, argb);
            pane(out, origin, shape, shape.wide() - 0.5F, back, shape.wide() - 0.5F, back + 1, argb);
        }
    }

    private static void pane(VertexConsumer out, Matrix4f origin, PwrShape shape, float x0, float z0, float x1, float z1, int argb) {
        out.addVertex(origin, x0, PwrShape.GLASS_FROM, z0).setColor(argb);
        out.addVertex(origin, x1, PwrShape.GLASS_FROM, z1).setColor(argb);
        out.addVertex(origin, x1, shape.glassTo(), z1).setColor(argb);
        out.addVertex(origin, x0, shape.glassTo(), z0).setColor(argb);
    }

    @Override
    public AABB getRenderBoundingBox(PwrMachine reactor) {
        return reactor.isFormed() ? reactor.structureBounds().inflate(0.3).expandTowards(0, ABOVE, 0) : new AABB(reactor.getBlockPos());
    }

    @Override
    public boolean shouldRenderOffScreen(PwrMachine reactor) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
