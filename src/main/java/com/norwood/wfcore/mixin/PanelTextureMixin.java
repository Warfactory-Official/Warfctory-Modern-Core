package com.norwood.wfcore.mixin;

import brachy.modularui.drawable.UITexture;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/** The pack's brushed panels have cut corners wider than the borders GregTech and ModularUI slice them with. */
@Mixin(value = UITexture.Builder.class, remap = false)
public abstract class PanelTextureMixin {

    @Unique
    private static final Map<String, Integer> WFCORE$CORNERS = Map.ofEntries(
            Map.entry("modularui:textures/gui/background/display.png", 6), Map.entry("modularui:textures/gui/background/display_small.png", 6),
            Map.entry("modularui:textures/gui/background/menu.png", 6), Map.entry("modularui:textures/gui/background/background.png", 6),
            Map.entry("modularui:textures/gui/background/vanilla_background.png", 6), Map.entry("gtceu:textures/gui/base/display.png", 6),
            Map.entry("gtceu:textures/gui/base/display_bronze.png", 6), Map.entry("gtceu:textures/gui/base/display_steel.png", 6),
            Map.entry("gtceu:textures/gui/base/background_popup.png", 6), Map.entry("gtceu:textures/gui/primitive/primitive_background.png", 6),
            Map.entry("gtceu:textures/gui/base/background.png", 5), Map.entry("gtceu:textures/gui/base/background_bronze.png", 5),
            Map.entry("gtceu:textures/gui/base/background_steel.png", 5), Map.entry("gtceu:textures/gui/base/background_inverse.png", 5));

    @Unique
    private boolean wfcore$sliced;

    @Inject(method = "build", at = @At("RETURN"), cancellable = true)
    private void wfcore$slice(CallbackInfoReturnable<UITexture> cir) {
        Integer corner = wfcore$sliced ? null : WFCORE$CORNERS.get(cir.getReturnValue().location.toString());
        if (corner == null) return;
        wfcore$sliced = true;
        cir.setReturnValue(((UITexture.Builder) (Object) this).adaptable(corner).tiled().build());
    }
}
