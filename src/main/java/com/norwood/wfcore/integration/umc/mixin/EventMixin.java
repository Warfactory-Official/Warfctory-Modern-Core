package com.norwood.wfcore.integration.umc.mixin;

import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * UMC subscribes lazily (e.g. {@code BlockRender} static init -> {@code ClientEvents.TICK.subscribe}), from any thread,
 * while {@code execute} iterates => CME crash in client tick. Copy-on-write: snapshot iteration, insertion order and
 * dedupe kept.
 */
@Mixin(targets = "cam72cam.mod.event.Event", remap = false)
public abstract class EventMixin {

    @Shadow @Final @Mutable Set<Object> pre;
    @Shadow @Final @Mutable Set<Object> callbacks;
    @Shadow @Final @Mutable Set<Object> post;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void wfcore$copyOnWrite(CallbackInfo ci) {
        pre = new CopyOnWriteArraySet<>();
        callbacks = new CopyOnWriteArraySet<>();
        post = new CopyOnWriteArraySet<>();
    }
}
