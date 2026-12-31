package com.norwood.wfcore.mixin;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.server.WorldLoader;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.norwood.wfcore.client.title.WorldLoading;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WorldOpenFlows.class)
public class WorldOpenFlowsLoadingMixin {
    @WrapOperation(method = "loadWorldDataBlocking", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/WorldLoader;load(Lnet/minecraft/server/WorldLoader$InitConfig;Lnet/minecraft/server/WorldLoader$WorldDataSupplier;Lnet/minecraft/server/WorldLoader$ResultFactory;Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private <D, R> CompletableFuture<R> wfcore$loadOffThread(WorldLoader.InitConfig config, WorldLoader.WorldDataSupplier<D> data,
            WorldLoader.ResultFactory<D, R> result, Executor background, Executor game, Operation<CompletableFuture<R>> original) {
        return WorldLoading.start(thread -> original.call(config, data, result, background, thread));
    }

    @WrapOperation(method = "loadWorldDataBlocking", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;managedBlock(Ljava/util/function/BooleanSupplier;)V"))
    private void wfcore$drawWhileLoading(Minecraft mc, BooleanSupplier done, Operation<Void> original) {
        WorldLoading.await(mc, done);
    }
}
