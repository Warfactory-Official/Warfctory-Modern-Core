package com.norwood.wfcore.mixin;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface MinecraftFrameInvoker {
    @Invoker("runTick")
    void wfcore$runTick(boolean renderLevel);
}
