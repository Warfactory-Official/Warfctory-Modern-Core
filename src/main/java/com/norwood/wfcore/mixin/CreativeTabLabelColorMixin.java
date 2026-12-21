package com.norwood.wfcore.mixin;

import net.minecraft.world.item.CreativeModeTab;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.norwood.wfcore.client.gui.VanillaTheme;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CreativeModeTab.class)
public class CreativeTabLabelColorMixin {
    @ModifyReturnValue(method = "getLabelColor", at = @At("RETURN"))
    private int wfcore$label(int color) {
        return VanillaTheme.label(color);
    }
}
