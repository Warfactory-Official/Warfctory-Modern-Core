package com.norwood.wfcore.mixin;

import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Voxy draws its LOD where Sodium has an empty section, and a section with every block masked is empty: masked sections stay listed as drawn. */
@Pseudo
@Mixin(targets = "me.cortex.voxy.client.core.rendering.ChunkBoundRenderer", remap = false)
public abstract class VoxyMaskMixin {

    @Shadow
    @Final
    private Long2IntOpenHashMap chunk2idx;
    @Shadow
    @Final
    private LongOpenHashSet addQueue;
    @Shadow
    @Final
    private LongOpenHashSet remQueue;

    /** Masked section -> whether Sodium has something in it. */
    @Unique
    private final Long2BooleanOpenHashMap wfcore$held = new Long2BooleanOpenHashMap();
    @Unique
    private LongSet wfcore$seen = LongSets.EMPTY_SET;

    @Shadow
    public abstract void addSection(long pos);

    @Shadow
    public abstract void removeSection(long pos);

    @Inject(method = "addSection", at = @At("HEAD"), cancellable = true)
    private void wfcore$holdAdded(long pos, CallbackInfo ci) {
        if (!wfcore$held.containsKey(pos)) return;
        wfcore$held.put(pos, true);
        ci.cancel();
    }

    @Inject(method = "removeSection", at = @At("HEAD"), cancellable = true)
    private void wfcore$holdRemoved(long pos, CallbackInfo ci) {
        if (!wfcore$held.containsKey(pos)) return;
        wfcore$held.put(pos, false);
        ci.cancel();
    }

    @Inject(method = "reset", at = @At("TAIL"))
    private void wfcore$forget(CallbackInfo ci) {
        wfcore$held.clear();
        wfcore$seen = LongSets.EMPTY_SET;
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void wfcore$follow(CallbackInfo ci) {
        LongSet masked = RenderMaskManager.getMaskedSections();
        if (masked == wfcore$seen) return;
        for (LongIterator old = wfcore$seen.iterator(); old.hasNext();) {
            long pos = old.nextLong();
            if (!masked.contains(pos) && !wfcore$held.remove(pos)) removeSection(pos);
        }
        for (LongIterator now = masked.iterator(); now.hasNext();) {
            long pos = now.nextLong();
            if (wfcore$held.containsKey(pos)) continue;
            boolean drawn = addQueue.contains(pos) || chunk2idx.containsKey(pos) && !remQueue.contains(pos);
            if (!drawn) addSection(pos);
            wfcore$held.put(pos, drawn);
        }
        wfcore$seen = masked;
    }
}
