package com.norwood.wfcore.mixin;

import net.irisshaders.iris.mixin.LevelRendererAccessor;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.client.render.assembly.AircraftLines;
import com.norwood.wfcore.client.render.assembly.AssemblyLines;
import com.norwood.wfcore.client.render.assembly.MissileLines;
import com.norwood.wfcore.client.render.assembly.ShipyardLines;
import com.norwood.wfcore.integration.combinedassault.VehicleGate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Iris's shadow pass raises no RenderLevelStageEvent. */
@Mixin(value = ShadowRenderer.class, remap = false)
abstract class IrisShadowRendererMixin {

    @Inject(method = "renderEntities", at = @At("HEAD"))
    private void wfcore$assemblyLines(LevelRendererAccessor level, EntityRenderDispatcher dispatcher,
                                      MultiBufferSource.BufferSource buffers, PoseStack view, float partial, Frustum frustum,
                                      double x, double y, double z, CallbackInfoReturnable<Integer> cir) {
        if (VehicleGate.isLoaded()) {
            AssemblyLines.draw(view.last().pose(), frustum, new Vec3(x, y, z), partial);
            AircraftLines.draw(view.last().pose(), frustum, new Vec3(x, y, z), partial);
            ShipyardLines.draw(view.last().pose(), frustum, new Vec3(x, y, z), partial);
            MissileLines.draw(view.last().pose(), frustum, new Vec3(x, y, z), partial);
        }
    }
}
