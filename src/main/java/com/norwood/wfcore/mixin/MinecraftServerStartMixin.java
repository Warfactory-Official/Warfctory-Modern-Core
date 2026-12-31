package com.norwood.wfcore.mixin;

import net.minecraft.client.Minecraft;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.norwood.wfcore.client.title.WorldLoading;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public class MinecraftServerStartMixin {
    @WrapOperation(method = "doWorldLoad", at = @At(value = "INVOKE", target = "Ljava/lang/Thread;yield()V"))
    private void wfcore$drawUntilServerStarts(Operation<Void> original) {
        WorldLoading.frame((Minecraft) (Object) this);
    }
}
