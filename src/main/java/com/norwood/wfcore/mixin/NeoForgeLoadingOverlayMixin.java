package com.norwood.wfcore.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.neoforged.fml.earlydisplay.DisplayWindow;
import net.neoforged.fml.loading.progress.ProgressMeter;
import net.neoforged.neoforge.client.loading.NeoForgeLoadingOverlay;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.norwood.wfcore.client.title.LoadingArt;

import java.util.Optional;
import java.util.function.Consumer;

@Mixin(NeoForgeLoadingOverlay.class)
public class NeoForgeLoadingOverlayMixin {
    @Final
    @Shadow
    private ReloadInstance reload;
    @Final
    @Shadow
    private Consumer<Optional<Throwable>> onFinish;
    @Final
    @Shadow
    private DisplayWindow displayWindow;
    @Final
    @Shadow
    private ProgressMeter progressMeter;
    @Unique
    private LoadingArt wfcore$art;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void wfcore$render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (wfcore$art == null) {
            wfcore$art = new LoadingArt((Overlay) (Object) this, reload, onFinish, false, () -> {
                progressMeter.complete();
                displayWindow.close();
            });
        }
        wfcore$art.render(graphics, mouseX, mouseY, partialTick);
        ci.cancel();
    }
}
