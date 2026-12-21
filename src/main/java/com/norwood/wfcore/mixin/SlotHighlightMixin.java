package com.norwood.wfcore.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import com.norwood.wfcore.client.gui.VanillaTheme;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(AbstractContainerScreen.class)
public class SlotHighlightMixin {
    @ModifyVariable(method = "renderSlotHighlight(Lnet/minecraft/client/gui/GuiGraphics;IIII)V", at = @At("HEAD"), argsOnly = true, index = 4)
    private static int wfcore$color(int color) {
        return VanillaTheme.slotHighlight(color);
    }
}
