package com.norwood.wfcore.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.norwood.wfcore.client.title.TitleConfig;

@Mixin(Minecraft.class)
public class MinecraftInitialScreensMixin {
    @ModifyExpressionValue(method = "addInitialScreens", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Options;onboardAccessibility:Z"))
    private boolean wfcore$welcomeScreen(boolean pending) {
        return pending && TitleConfig.welcomeScreen();
    }
}
