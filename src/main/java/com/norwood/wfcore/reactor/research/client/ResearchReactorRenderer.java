package com.norwood.wfcore.reactor.research.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.reactor.research.ResearchReactorControls;
import com.norwood.wfcore.reactor.research.ResearchReactorMachine;
import com.norwood.wfcore.reactor.research.ResearchReactorSim;
import com.wf.gemrender.light.Lights;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** The reactor and the blue light of its core. Measures must match {@code research_kit.glb}. */
public class ResearchReactorRenderer implements BlockEntityRenderer<ResearchReactorMachine> {

    private static final MeshKit KIT = new MeshKit(WFCore.id("model/reactor/research_kit.glb"));
    private static final int WHITE = 0xFFFFFFFF, SPENT = 0xFF6A5A48, BLUE = 0x2080FF;
    private static final float ROD_TRAVEL = 0.6F, PRESSED = 0.07F, PLATE_X = 0.15F, PLATE_Z = 0.21F, CAPSULE_Y = 0.16F, CAPSULE_Z = -0.37F;
    private static final float LIGHT_RANGE = 10, LIGHT = 26;

    public ResearchReactorRenderer(BlockEntityRendererProvider.Context context) {}

    /** Light on the pool's walls and water. */
    public static void registerLights() {
        Lights.register((sink, partialTick) -> {
            for (ResearchReactorMachine reactor : ResearchReactorControls.seen()) {
                float glow = shimmer(reactor, partialTick);
                if (glow <= 0.01F || reactor.getLevel() != Minecraft.getInstance().level) continue;
                Vec3 at = reactor.core();
                sink.point(at.x, at.y, at.z, LIGHT_RANGE, BLUE, LIGHT * glow, true);
            }
        });
    }

    private static float shimmer(ResearchReactorMachine reactor, float partialTick) {
        float time = reactor.getLevel().getGameTime() % 24_000 + partialTick;
        return reactor.getGlow(partialTick) * (0.94F + 0.04F * Mth.sin(time * 0.31F) + 0.02F * Mth.sin(time * 0.83F));
    }

    @Override
    public void render(ResearchReactorMachine reactor, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Matrix4f origin = new Matrix4f(pose.last().pose()).translate(0.5F, 0, 0.5F).rotateY((180 - reactor.getFrontFacing().toYRot()) * Mth.DEG_TO_RAD);
        float glow = shimmer(reactor, partialTick);
        if (reactor.getGlow(1) >= CoreGlow.LEAST) CoreGlow.keep(reactor);
        MeshKit.Parts kit = KIT.parts();
        if (kit == null) return;
        BlockPos foot = reactor.getBlockPos();
        int body = LevelRenderer.getLightColor(reactor.getLevel(), foot.above(ResearchReactorMachine.BLOCKS - 1));
        kit.draw(kit.part("body"), origin, body, WHITE);
        kit.draw(kit.part("button"), new Matrix4f(origin).translate(0, 0, PRESSED * reactor.getButton(partialTick)), body, WHITE);
        kit.draw(kit.part("rods"), new Matrix4f(origin).translate(0, ROD_TRAVEL * reactor.getLift(partialTick), 0), body, WHITE);
        for (int i = 0; i < ResearchReactorSim.PLATES; i++) {
            if (reactor.slotItem(i) == 0) continue;
            float x = (i % ResearchReactorSim.COLUMNS - 1.5F) * PLATE_X, z = (i / ResearchReactorSim.COLUMNS - 1) * PLATE_Z;
            boolean lit = glow > 0.02F;
            int argb = lit ? mix(0xFF3A6E96, 0xFFC8F6FF, glow) : reactor.slotSpent(i) ? SPENT : WHITE;
            kit.draw(kit.part("plate"), new Matrix4f(origin).translate(x, 0, z), lit ? LightTexture.FULL_BRIGHT : body, argb);
        }
        for (int i = 0; i < ResearchReactorMachine.CAPSULES; i++) {
            if (reactor.slotItem(ResearchReactorSim.PLATES + i) == 0) continue;
            kit.draw(kit.part("capsule"), new Matrix4f(origin).rotate(new Quaternionf().rotateY(-i * Mth.HALF_PI)).translate(0, CAPSULE_Y, CAPSULE_Z), body, WHITE);
        }
    }

    private static int mix(int from, int to, float share) {
        return FastColor.ARGB32.lerp(Mth.clamp(share, 0, 1), from, to);
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(ResearchReactorMachine reactor) {
        return new AABB(reactor.getBlockPos()).expandTowards(0, 3, 0).inflate(2);
    }
}
