package com.norwood.wfcore.power.heat.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.power.heat.StirlingMachine;
import org.joml.Matrix4f;

/** Twin beam engine; the crank's angle places every other part. */
public class StirlingRenderer extends HeatRenderer<StirlingMachine> {

    private static final MeshKit KIT = new MeshKit(WFCore.id("model/reactor/small_stirling_kit.glb"));
    private static final int WHITE = 0xFFFFFFFF, HOT = 0xFFFF6A24, EMBERS = 0xFF34302E;
    private static final float GLOW_FROM = 450, GLOW_TO = 1200;

    public StirlingRenderer(BlockEntityRendererProvider.Context context) {
        super(180);
    }

    @Override
    protected void draw(StirlingMachine engine, Matrix4f middle, int light, float partialTick) {
        MeshKit.Parts kit = KIT.parts();
        if (kit == null) return;
        Matrix4f origin = middle.translate(0, 0, -1.5F);
        int lit = LevelRenderer.getLightColor(engine.getLevel(), engine.cell(1, 2, 1)), metal = engine.color();
        boolean burning = engine.readout(StirlingMachine.SHARE) > 0;
        float glow = Mth.clamp((engine.readout(StirlingMachine.CELSIUS) - GLOW_FROM) / (GLOW_TO - GLOW_FROM), 0, 1);
        int hotLight = LightTexture.pack(Math.max(LightTexture.block(lit), Math.round(15 * glow)), LightTexture.sky(lit));
        kit.draw(kit.part("shell"), origin, lit, WHITE);
        kit.draw(kit.part("fire"), origin, burning ? FULL_BRIGHT : lit, burning ? WHITE : EMBERS);
        if (metal != 0) kit.pane("glass", origin, lit);
        for (int side = 0; side < StirlingMachine.HEADS; side++) {
            StirlingLinkage at = StirlingLinkage.at(engine.angle(partialTick) + side * Mth.HALF_PI);
            draw(kit, "wheel" + side, origin, StirlingLinkage.WHEEL_X, StirlingLinkage.WHEEL_Y, at.crank(), lit, WHITE);
            draw(kit, "crod" + side, origin, at.pinX(), at.pinY(), at.crossRod(), lit, WHITE);
            draw(kit, "brod" + side, origin, at.pinX(), at.pinY(), at.beamRod(), lit, WHITE);
            draw(kit, "beam" + side, origin, StirlingLinkage.PIVOT_X, StirlingLinkage.PIVOT_Y, at.beam(), lit, WHITE);
            draw(kit, "piston" + side, origin, StirlingLinkage.PISTON_X, at.pistonY(), 0, lit, WHITE);
            draw(kit, "link" + side, origin, StirlingLinkage.PISTON_X, at.pistonY(), at.link(), lit, WHITE);
            draw(kit, "displacer" + side, origin, at.crossX(), StirlingLinkage.WHEEL_Y, 0, lit, WHITE);
            if (metal != 0) draw(kit, "hot" + side, origin, at.crossX(), StirlingLinkage.WHEEL_Y, 0, hotLight, FastColor.ARGB32.lerp(glow, metal, HOT));
        }
    }

    private static void draw(MeshKit.Parts kit, String part, Matrix4f origin, float x, float y, float turn, int light, int argb) {
        kit.draw(kit.part(part), new Matrix4f(origin).translate(x, y, 0).rotateZ(turn), light, argb);
    }
}
