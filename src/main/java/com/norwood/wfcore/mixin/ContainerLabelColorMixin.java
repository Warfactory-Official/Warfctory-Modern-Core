package com.norwood.wfcore.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;

import com.norwood.wfcore.client.gui.VanillaTheme;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin({ AbstractContainerScreen.class, InventoryScreen.class, MerchantScreen.class })
public class ContainerLabelColorMixin {
    @ModifyConstant(method = "renderLabels(Lnet/minecraft/client/gui/GuiGraphics;II)V", constant = @Constant(intValue = VanillaTheme.LABEL))
    private int wfcore$label(int color) {
        return VanillaTheme.label(color);
    }
}
