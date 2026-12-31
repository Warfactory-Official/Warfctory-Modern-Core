package com.norwood.wfcore.client.render.gltf;

import java.util.Arrays;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

import com.norwood.wfcore.WFCore;
import com.wf.gemrender.direct.DirectPass;
import com.wf.gemrender.direct.DirectRenderer;
import com.wf.gemrender.direct.DrawLook;
import com.wf.gemrender.direct.TextureSlots;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.texture.Paint;
import com.wf.gemrender.texture.VariantUv;

import org.joml.Matrix4f;

/** Belt of tools/drive_belts.py: stands still, its sheet runs. */
public final class DriveBelt {

    /** In a sheet. */
    private static final int PERIODS = 3;

    private final MachineModel model;
    private final float period;

    /** @param period blocks, as printed by the tool */
    public DriveBelt(String name, float period) {
        model = new MachineModel(WFCore.id("model/" + name + ".glb"));
        this.period = period;
    }

    /** @param run blocks, clockwise in the plane the tool lays it out in */
    public void draw(Matrix4f at, float run, int light) {
        GemRenderGltfModel belt = model.model();
        if (belt == null) {
            return;
        }
        Matrix4f[] palette = belt.newPalette();
        Arrays.setAll(palette, slot -> new Matrix4f());
        DirectRenderer.submitPalette(belt, palette, null, at, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, DirectPass.LEVEL,
                new VariantUv(Mth.frac(run / period) / PERIODS, 0), TextureSlots.NONE, DrawLook.BODY, Paint.NONE, belt.paintReference(), null);
    }
}
