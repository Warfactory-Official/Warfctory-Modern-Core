package com.norwood.wfcore.power.engine.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.power.engine.EngineReadout;
import com.norwood.wfcore.power.engine.PortableEngineMachine;
import org.joml.Matrix4f;

/** The portable generator: pistons in the metal of the set follow the crank. Measures must match {@code engine_portable_kit.glb}. */
public class PortableEngineRenderer implements BlockEntityRenderer<PortableEngineMachine> {

    private static final MeshKit KIT = new MeshKit(WFCore.id("model/reactor/engine_portable_kit.glb"));
    private static final float AXIS = 0.32F, THROW = 0.05F, ROD = 0.19F, CROWN = 0.055F, ROOF = 0.385F, FLASH = 90;
    private static final float[] ONE_ROW = { -0.17F }, TWO_ROWS = { -0.06F, -0.28F };
    private static final int WHITE = 0xFFFFFFFF, FLAME = 0xFFFF9020, BRIGHT = 0xF000F0;

    public PortableEngineRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(PortableEngineMachine engine, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        MeshKit.Parts kit = KIT.parts();
        if (kit == null) return;
        int lit = LevelRenderer.getLightColor(engine.getLevel(), engine.getBlockPos().above()), count = engine.cylinders();
        EngineReadout readout = engine.readout();
        float crank = engine.crank(partialTick);
        Matrix4f origin = new Matrix4f(pose.last().pose()).translate(0.5F, 0, 0.5F).rotateY(-engine.getFrontFacing().toYRot() * Mth.DEG_TO_RAD);
        if (readout.rpm() > 0) origin.translate(Mth.sin(crank * Mth.DEG_TO_RAD * 2) * 0.003F, 0, 0);
        kit.draw(kit.part("shell" + count), origin, lit, WHITE);
        kit.draw(kit.part("fan"), new Matrix4f(origin).translate(0, AXIS, 0).rotateZ(crank * Mth.DEG_TO_RAD), lit, WHITE);
        int metal = readout.color(0);
        if (metal == 0) return;
        float[] rows = count == 2 ? ONE_ROW : TWO_ROWS;
        for (int i = 0; i < count; i++) piston(kit, origin, lit, readout, metal, i % 2 == 0 ? -1 : 1, rows[i / 2], 180 * (i / 2), count, crank);
    }

    private static void piston(MeshKit.Parts kit, Matrix4f origin, int light, EngineReadout readout, int metal, int side, float z, int pin, int count, float crank) {
        float fires = Math.floorMod(-45 * side - pin, 360) + (side < 0 ? 360 : 0), cycle = (crank - fires + 720) % 720, angle = cycle * Mth.DEG_TO_RAD;
        float across = THROW * Mth.sin(angle), up = THROW * Mth.cos(angle), height = up + Mth.sqrt(ROD * ROD - across * across);
        Matrix4f at = new Matrix4f(origin).translate(0, AXIS, z).rotateZ(-side * Mth.PI / 4);
        kit.draw(kit.part("piston" + count), new Matrix4f(at).translate(0, height, 0), light, metal);
        kit.draw(kit.part("rod"), new Matrix4f(at).translate(across, up, 0).rotateZ((float) Math.asin(across / ROD)), light, WHITE);
        if (readout.eu() <= 0 || cycle >= FLASH) return;
        float crown = height + CROWN;
        kit.draw(kit.part("flame" + count), new Matrix4f(at).translate(0, crown, 0).scale(1, Math.max(0.01F, ROOF - crown), 1), BRIGHT, FLAME);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
