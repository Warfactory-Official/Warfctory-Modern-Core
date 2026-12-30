package com.norwood.wfcore.power.engine.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.power.engine.EngineMachine;
import com.norwood.wfcore.power.engine.EngineReadout;
import com.norwood.wfcore.power.engine.EngineSize;
import org.joml.Matrix4f;

/** The sloped shell and crankshaft in one mesh each, pistons and rods following the crank; shakes when cylinders are lost. */
public class EngineRenderer implements BlockEntityRenderer<EngineMachine> {

    private record Works(MeshKit kit, float axis, float crankThrow, float rod, float roof, float fan) {}

    private static final Works SMALL = new Works(new MeshKit(WFCore.id("model/reactor/engine_small_kit.glb")), 1.5F, 0.35F, 1.25F, 1.85F, 1.65625F),
            LARGE = new Works(new MeshKit(WFCore.id("model/reactor/engine_kit.glb")), 5 / 3F, 7 / 15F, 5 / 3F, 2.475F, 1.90625F);
    /** Crank pin of each row, degrees; both cylinders of a row share it. */
    private static final int[] PINS = { 0, 90, 270, 180, 45, 135, 315, 225 };
    private static final float BANK = 0.07F, REAR = 3.5F, FAN_GEAR = 0.5F, CROWN = 0.18F, FLASH = 90;
    private static final int WHITE = 0xFFFFFFFF, CHARRED = 0xFF303030, FLAME = 0xFFFF9020, BRIGHT = 0xF000F0;

    public EngineRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(EngineMachine engine, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        Works works = engine.size() == EngineSize.SMALL ? SMALL : LARGE;
        MeshKit.Parts kit = works.kit.parts();
        if (!engine.isFormed() || kit == null) return;
        int rows = engine.rows(), lit = LevelRenderer.getLightColor(engine.getLevel(), engine.getBlockPos().relative(engine.getFrontFacing()).above(engine.size().top));
        var readout = engine.readout();
        float crank = engine.crank(partialTick);
        Matrix4f origin = new Matrix4f(pose.last().pose()).translate(0.5F, 0, 0.5F).rotateY(-engine.getFrontFacing().toYRot() * Mth.DEG_TO_RAD);
        if (readout.rpm() > 0) {
            float shake = 0.004F + 0.012F * Integer.bitCount(engine.blownSlots());
            origin.translate(Mth.sin(crank * Mth.DEG_TO_RAD * 2) * shake, 0, 0);
        }
        kit.draw(kit.shared("shell" + rows, shell -> shell(shell, rows)), origin, lit, WHITE);
        kit.draw(kit.shared("crank" + rows, shaft -> shaft(shaft, rows)), new Matrix4f(origin).translate(0, works.axis, 0).rotateZ(crank * Mth.DEG_TO_RAD), lit, WHITE);
        kit.draw(kit.part("fan"), new Matrix4f(origin).translate(0, works.fan, -rows - REAR).rotateZ(crank * FAN_GEAR * Mth.DEG_TO_RAD), lit, WHITE);
        for (int slot = 0; slot < rows * 2; slot++) cylinder(works, kit, origin, lit, readout, slot, crank);
    }

    private static Matrix4f slice(int back) {
        return new Matrix4f().translation(0, 0, -back);
    }

    private static void shell(MeshKit.Parts.Assembly shell, int rows) {
        shell.put("front", slice(0)).put("plate_V" + rows * 2, slice(0)).put("tail", slice(rows + 1)).put("rear", slice(rows + 2));
        for (int slot = 0; slot < rows * 2; slot++) {
            if (slot % 2 == 0) shell.put("bay", slice(slot / 2 + 1));
            shell.put("head" + (slot + 1), slice(slot / 2 + 1));
        }
    }

    private static void shaft(MeshKit.Parts.Assembly shaft, int rows) {
        for (int row = 0; row < rows; row++) shaft.put("throw", slice(row + 1).rotateZ(PINS[row] * Mth.DEG_TO_RAD));
        shaft.put("flywheel", slice(rows + 1));
    }

    private static void cylinder(Works works, MeshKit.Parts kit, Matrix4f origin, int light, EngineReadout readout, int slot, float crank) {
        int side = slot % 2 == 0 ? -1 : 1, color = readout.color(slot);
        Matrix4f at = new Matrix4f(origin).translate(0, works.axis, -1 - slot / 2 + side * BANK);
        if (side < 0) at.rotateY(Mth.PI);
        at.rotateZ(-Mth.PI / 4);
        kit.draw(kit.part("jacket"), at, light, readout.wear(slot) == -2 ? CHARRED : WHITE);
        if (color == 0) return;
        float fires = Math.floorMod(-45 * side - PINS[slot / 2], 360) + (side < 0 ? 360 : 0);
        float cycle = (crank - fires + 720) % 720, angle = cycle * Mth.DEG_TO_RAD;
        float across = works.crankThrow * Mth.sin(angle), up = works.crankThrow * Mth.cos(angle), pin = up + Mth.sqrt(works.rod * works.rod - across * across);
        kit.draw(kit.part("piston"), new Matrix4f(at).translate(0, pin, 0), light, color);
        kit.draw(kit.part("rod"), new Matrix4f(at).translate(-across * side, up, 0).rotateZ(-side * (float) Math.asin(across / works.rod)), light, WHITE);
        if (readout.eu() <= 0 || cycle >= FLASH) return;
        float crown = pin + CROWN;
        kit.draw(kit.part("flame"), new Matrix4f(at).translate(0, crown, 0).scale(1, Math.max(0.02F, works.roof - crown), 1), BRIGHT, FLAME);
    }

    @Override
    public boolean shouldRenderOffScreen(EngineMachine engine) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(EngineMachine engine) {
        return engine.structureBounds();
    }
}
